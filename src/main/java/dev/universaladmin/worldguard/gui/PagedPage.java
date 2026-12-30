package dev.universaladmin.worldguard.gui;

import dev.universaladmin.gui.AbstractGuiPage;
import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.GuiLayout;
import dev.universaladmin.gui.GuiPageId;
import dev.universaladmin.gui.GuiRenderContext;
import dev.universaladmin.gui.GuiView;
import dev.universaladmin.gui.Pagination;
import dev.universaladmin.localization.LocaleScope;
import dev.universaladmin.worldguard.FontWidth;
import dev.universaladmin.worldguard.WorldGuardPermissions;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * A list with pages whose entries are cheap to name and not so cheap to look at: {@link #load} answers with all of
 * them, {@link #entry} is only asked about those on the page that is shown.
 */
abstract class PagedPage<T> extends AbstractGuiPage {

    protected final RegionGui gui;
    /**
     * Where each viewer is. Kept in the page and not in the session, so that another world's list starts at its own
     * beginning; by viewer, because everybody shares the page of the main menu.
     */
    private final Map<UUID, Integer> pages = new ConcurrentHashMap<>();

    PagedPage(GuiPageId id, RegionGui gui) {
        super(id, gui.framework(), gui.messages());
        this.gui = gui;
    }

    /** What the title says in at most {@code width} pixels ({@link FontWidth}). */
    abstract Component heading(int width);

    abstract CompletableFuture<List<T>> load(Player viewer);

    abstract GuiButton entry(Player viewer, T item);

    /** What would be here, and how it gets there. */
    abstract GuiItem nothingHere(Player viewer);

    /** The buttons left and right of the paging. */
    void controls(GuiRenderContext context) {
    }

    @Override
    protected boolean mayOpen(Player viewer) {
        return viewer.hasPermission(WorldGuardPermissions.VIEW.value());
    }

    @Override
    protected final Component title(Player viewer) {
        return heading(FontWidth.MENU_TITLE);
    }

    /** Has room for the whole name. */
    @Override
    protected final GuiItem header(Player viewer) {
        return GuiItem.of(framework.style().icon(id()), heading(Integer.MAX_VALUE));
    }

    @Override
    protected final void renderContent(GuiRenderContext context) {
        controls(context);
        CompletableFuture<List<T>> loading = load(context.viewer());
        if (loading.isDone() && !loading.isCompletedExceptionally()) {
            show(context, loading.join());
            return;
        }
        note(context.view(), GuiItem.of(framework.icons().loading(), text("gui.loading")));
        // Several players can wait for the same list; everybody reads it in their own language.
        String locale = LocaleScope.current();
        loading.whenComplete((items, error) -> gui.scheduler().runOnMainThread(() -> LocaleScope.run(locale, () -> {
            if (!context.view().isOpenFor(context.viewer())) {
                return;
            }
            context.view().clearContentArea();
            if (error != null) {
                gui.platform().logger().log(Level.WARNING, "Could not load " + id(), error);
                note(context.view(), GuiItem.of(framework.icons().error(), text("gui.error")));
                return;
            }
            show(context, items);
        })));
    }

    private void show(GuiRenderContext context, List<T> items) {
        GuiView view = context.view();
        Player viewer = context.viewer();
        if (items.isEmpty()) {
            note(view, nothingHere(viewer));
            return;
        }
        Pagination<T> pagination = new Pagination<>(items, GuiLayout.contentSize(), pages.getOrDefault(viewer.getUniqueId(), 0)).clamped();
        int page = pagination.currentPage();
        List<T> shown = pagination.currentPageItems();
        for (int i = 0; i < shown.size(); i++) {
            view.place(GuiLayout.contentSlot(i), entry(viewer, shown.get(i)), viewer);
        }
        if (pagination.hasPrevious()) {
            view.place(GuiLayout.PREVIOUS_PAGE_SLOT, turn(framework.icons().previousPage(), "gui.previous-page", page - 1), viewer);
        }
        view.place(GuiLayout.PAGE_INDICATOR_SLOT, GuiItem.of(framework.icons().pageIndicator(),
                text("gui.page-indicator", pagination.displayPage(), pagination.displayMaxPage())));
        if (pagination.hasNext()) {
            view.place(GuiLayout.NEXT_PAGE_SLOT, turn(framework.icons().nextPage(), "gui.next-page", page + 1), viewer);
        }
    }

    private GuiButton turn(Material icon, String key, int to) {
        return GuiButton.of(GuiItem.of(icon, text(key)), click -> {
            pages.put(click.viewer().getUniqueId(), to);
            this.open(click.viewer());
        });
    }

    private static void note(GuiView view, GuiItem item) {
        view.place(GuiLayout.contentSlot(GuiLayout.contentSize() / 2), item);
    }
}
