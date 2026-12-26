package de.kalypzo.pansync.paper.husksync;

import de.kalypzo.pansync.paper.item.ItemNbt;
import java.io.IOException;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** The server this plugin runs on. */
public final class PaperImportServer implements ImportServer {

    @Override
    public CompoundBinaryTag lift(CompoundBinaryTag item) throws IOException {
        return ItemNbt.parse(ItemStack.deserializeBytes(ItemNbt.bytes(item)).serializeAsBytes());
    }

    @Override
    public void checkPdc(byte[] pdc) throws IOException {
        byte[][] again = new byte[1][];
        IOException[] failed = new IOException[1];
        new ItemStack(Material.STONE).editPersistentDataContainer(container -> { // any container will do
            try {
                container.readFromBytes(pdc, true);
                again[0] = container.serializeToBytes();
            } catch (IOException e) {
                failed[0] = e;
            }
        });
        if (failed[0] != null) throw failed[0];
        if (!ItemNbt.same(ItemNbt.plain(pdc), ItemNbt.plain(again[0]))) throw new IOException("PDC geht nicht auf");
    }
}
