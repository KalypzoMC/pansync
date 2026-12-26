package de.kalypzo.pansync.paper.storage;

import de.kalypzo.pantheon.data.Atomic;
import de.kalypzo.pantheon.data.Condition;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.data.Field;
import de.kalypzo.pantheon.data.Query;
import de.kalypzo.pantheon.data.RemoteDoc;
import de.kalypzo.pantheon.data.Store;
import de.kalypzo.pantheon.player.PlayerService;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The part of Pantheon panSync uses, in memory, with answers that get lost. */
public final class FakePlayers {

    public enum Trouble { NONE, OFFLINE, ANSWER_LOST }

    public final Map<UUID, Map<Field<?>, Object>> docs = new HashMap<>();
    /** For the next requests, one each; afterwards all is well. */
    public final List<Trouble> trouble = new ArrayList<>();

    /** Every save of these players is refused with an error, for example because it is too big. */
    final java.util.Set<UUID> tooBig = new java.util.HashSet<>();

    public final PlayerService service = proxy(PlayerService.class, (self, method, args) -> switch (method.getName()) {
        case "data" -> remote((UUID) args[0]);
        case "load" -> answer(() -> Optional.of(doc((UUID) args[0])));
        case "index" -> CompletableFuture.completedFuture(null);
        case "query" -> query(new ArrayList<>());
        default -> throw new UnsupportedOperationException(method.getName());
    });

    /** A store with one document. */
    public final Map<Field<?>, Object> stored = new HashMap<>();
    @SuppressWarnings("unchecked")
    public final Store store = proxy(Store.class, (self, method, args) -> switch (method.getName()) {
        case "load" -> answer(() -> stored.isEmpty() ? Optional.empty() : Optional.of(copy("", stored)));
        case "create" -> answer(() -> {
            if (!stored.isEmpty()) return false;
            ((Consumer<Doc>) args[1]).accept(proxy(Doc.class, (doc, setter, values) -> {
                stored.put((Field<?>) values[0], values[1]);
                return null;
            }));
            return true;
        });
        default -> throw new UnsupportedOperationException(method.getName());
    });

    public Map<Field<?>, Object> of(UUID player) {
        return docs.computeIfAbsent(player, p -> new HashMap<>());
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler);
    }

    private <T> CompletableFuture<T> answer(java.util.function.Supplier<T> request) {
        Trouble now = trouble.isEmpty() ? Trouble.NONE : trouble.removeFirst();
        if (now == Trouble.OFFLINE) return CompletableFuture.failedFuture(new IllegalStateException("offline"));
        T result = request.get();
        return now == Trouble.NONE ? CompletableFuture.completedFuture(result)
                : CompletableFuture.failedFuture(new IllegalStateException("no answer"));
    }

    private static Object read(Map<Field<?>, Object> doc, Field<?> field) {
        return doc.getOrDefault(field, field.defaultValue());
    }

    private Doc doc(UUID player) {
        return copy(player.toString(), of(player));
    }

    private static Doc copy(String id, Map<Field<?>, Object> now) {
        Map<Field<?>, Object> copy = Map.copyOf(now);
        return proxy(Doc.class, (self, method, args) -> switch (method.getName()) {
            case "id" -> id;
            case "get" -> read(copy, (Field<?>) args[0]);
            case "find" -> Optional.ofNullable(copy.get((Field<?>) args[0]));
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private Query query(List<Predicate<Map<Field<?>, Object>>> where) {
        return proxy(Query.class, (self, method, args) -> switch (method.getName()) {
            case "where" -> {
                where.add(doc -> holds(doc, (Field<?>) args[0], (Condition<?>) args[1]));
                yield self;
            }
            case "limit" -> self;
            case "fetch" -> answer(() -> docs.keySet().stream()
                    .filter(id -> where.stream().allMatch(w -> w.test(of(id)))).map(this::doc).toList());
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private RemoteDoc remote(UUID player) {
        return proxy(RemoteDoc.class, (self, method, args) -> {
            if (method.getName().equals("atomic")) return atomic(player);
            throw new AssertionError("Pantheon would replay an unconditional write over a newer state");
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Atomic atomic(UUID player) {
        List<Predicate<Map<Field<?>, Object>>> conditions = new ArrayList<>();
        List<Consumer<Map<Field<?>, Object>>> ops = new ArrayList<>();
        return proxy(Atomic.class, (self, method, args) -> {
            Field<?> field = args == null ? null : (Field<?>) args[0];
            switch (method.getName()) {
                case "require" -> conditions.add(doc -> holds(doc, field, (Condition<?>) args[1]));
                case "set" -> ops.add(doc -> doc.put(field, args[1]));
                case "unset" -> ops.add(doc -> doc.remove(field));
                case "add", "remove" -> ops.add(doc -> {
                    Collection now = (Collection) read(doc, field);
                    Collection next = now instanceof List ? new ArrayList(now) : new LinkedHashSet(now);
                    if (method.getName().equals("add")) next.add(args[1]);
                    else next.remove(args[1]);
                    doc.put(field, next);
                });
                case "commit" -> {
                    if (tooBig.contains(player) && ops.size() > 2) {
                        return CompletableFuture.failedFuture(new IllegalStateException("too big"));
                    }
                    return answer(() -> {
                        if (!conditions.stream().allMatch(c -> c.test(of(player)))) return false;
                        ops.forEach(op -> op.accept(of(player)));
                        return true;
                    });
                }
                default -> throw new UnsupportedOperationException(method.getName());
            }
            return self;
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean holds(Map<Field<?>, Object> doc, Field<?> field, Condition<?> condition) {
        Object value = read(doc, field);
        return switch (condition) {
            case Condition.Eq eq -> value != null && value.equals(eq.value());
            case Condition.Lt lt -> value != null && ((Comparable) value).compareTo(lt.value()) < 0;
            case Condition.Contains c -> value != null && ((Collection) value).contains(c.element());
            case Condition.Exists e -> doc.containsKey(field);
            case Condition.Not not -> !holds(doc, field, not.condition());
            default -> throw new UnsupportedOperationException(condition.toString());
        };
    }
}
