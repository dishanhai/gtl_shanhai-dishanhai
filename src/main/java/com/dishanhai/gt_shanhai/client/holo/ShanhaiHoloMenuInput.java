package com.dishanhai.gt_shanhai.client.holo;

import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuPanel.*;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuLayout.Board;
import com.dishanhai.gt_shanhai.common.holo.ShanhaiHoloMenuBoards;
import com.dishanhai.gt_shanhai.common.holo.ShanhaiHoloMenuInputRules;
import com.dishanhai.gt_shanhai.common.holo.ShanhaiHoloMenuNetwork;
import com.dishanhai.sh_better_ui.kernel.api.interaction.WorldInteractionGate;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/** 使用键、键盘与悬停只读同一张已绘制的板表。服务器仍负责开编辑器与执行命令。 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShanhaiHoloMenuInput {
    public static final String PREFIX = ShanhaiHoloMenuBoards.PREFIX;
    public static final ResourceLocation MODULE_ID = new ResourceLocation("dishanhai", "create_mk");
    private static final long CONFIRM_NANOS = 3_000_000_000L;
    private static final WorldInteractionGate COMMAND_CONFIRM = new WorldInteractionGate(CONFIRM_NANOS);
    private static long reviewAt;
    private static final int[][] CYCLE_KEYS = {
            {GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_END},
            {GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN},
            {GLFW.GLFW_KEY_LEFT_BRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET},
            {GLFW.GLFW_KEY_KP_4, GLFW.GLFW_KEY_KP_6},
            {GLFW.GLFW_KEY_INSERT, GLFW.GLFW_KEY_DELETE}
    };
    private static int prevKey, nextKey, enterKey, backKey;
    private static String pickHint, cycleHint, returnHint;
    private static final Matrix4f VIEW = new Matrix4f();
    private static final double AIM_LIMIT = Math.cos(Math.toRadians(1.5));
    private static LocalPlayer actor;
    private static ClientLevel level;
    private static Board[] boards;
    private static Vec3 anchor, camera, eye, look, keyboardLook;
    private static float frameYaw;
    private static int frameMode, restore = -1;
    private static long frameNanos;
    private static Item module;
    private static boolean useWasDown, captured, selfTestLogged, previewShown;
    private static boolean inputBlocked;
    private static int handledTick = Integer.MIN_VALUE;

    private ShanhaiHoloMenuInput() {}

    public static boolean isModule(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (module == null || module == Items.AIR) module = BuiltInRegistries.ITEM.get(MODULE_ID);
        return module != Items.AIR && stack.is(module);
    }

    private static boolean holding(Player player) {
        return isModule(player.getMainHandItem()) || isModule(player.getOffhandItem());
    }

    public static boolean moduleAnywhere(Player player) {
        if (player == null) return false;
        if (holding(player)) return true;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (isModule(inventory.getItem(i))) return true;
        }
        return false;
    }

    private static boolean foreground(Minecraft mc) {
        return mc.isWindowActive() && mc.getOverlay() == null && !mc.options.hideGui
                && (mc.screen == null || mc.screen instanceof ShanhaiHoloCommandScreen);
    }

    static boolean interactive() {
        return ShanhaiHoloMenuState.enabled() && ShanhaiHoloMenuAnim.open01() >= 1
                && !ShanhaiHoloMenuAnim.animating();
    }

    private static boolean current(Minecraft mc) {
        return boards != null && actor == mc.player && level == mc.level && actor.isAlive()
                && frameMode == ShanhaiHoloMenuState.panelMode() && foreground(mc) && interactive()
                && System.nanoTime() - frameNanos < 250_000_000L;
    }

    private static void invalidate() {
        boards = null;
        inputBlocked = false;
        restore = -1;
        keyboardLook = null;
        ShanhaiHoloMenuState.clearFocus();
    }

    static void setEnabled(boolean enabled) {
        if (enabled == ShanhaiHoloMenuState.enabled()) return;
        invalidate();
        cancelCommandConfirmation();
        ShanhaiHoloMenuState.setEnabled(enabled);
        if (!enabled) ShanhaiHoloMenuPending.clear();
    }

    static void navigate(int mode, int nextFocus) {
        invalidate();
        cancelCommandConfirmation();
        if (ShanhaiHoloMenuState.panelMode() == MODE_COMMAND && mode != MODE_COMMAND && mode != MODE_NONE) closePanel();
        ShanhaiHoloMenuState.setPanelMode(mode);
        restore = nextFocus;
    }

    /** 只把真正看得到的目标交给交互，过渡/失焦/旧世界均清空。 */
    static void onFrame(Minecraft mc, LocalPlayer player, Vec3 origin, float yaw, Board[] drawn,
                        RenderLevelStageEvent event) {
        if (!interactive() || !foreground(mc) || actor != player || level != mc.level || !player.isAlive()) {
            invalidate();
            return;
        }
        if (boards == null) resolveKeys(mc);
        boards = drawn;
        anchor = origin;
        frameYaw = yaw;
        frameMode = ShanhaiHoloMenuState.panelMode();
        eye = player.getEyePosition(event.getPartialTick());
        look = player.getViewVector(event.getPartialTick());
        camera = event.getCamera().getPosition();
        VIEW.set(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
        frameNanos = System.nanoTime();

        if (mc.screen instanceof ShanhaiHoloCommandScreen) {
            int input = COMMAND_INPUT_ROW * CELLS;
            inputBlocked = frameMode != MODE_COMMAND || !visible(input);
            if (inputBlocked) ShanhaiHoloMenuState.clearFocus();
            else focus(input, true);
            return;
        }
        int target = restore;
        restore = -1;
        if (target < 0 && ShanhaiHoloMenuState.keyboardFocus() && keyboardLook != null
                && keyboardLook.dot(look) >= AIM_LIMIT) target = selected();
        if (target >= 0 && !holding(actor) && enabledAt(target) && visible(target)) {
            if (keyboardLook == null) keyboardLook = look;
            focus(target, true);
        } else {
            keyboardLook = null;
            focus(aim(mc), false);
        }
    }

    private static boolean clear(Vec3 from, Vec3 end) {
        var block = level.clip(new ClipContext(from, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, actor));
        if (block.getType() != HitResult.Type.MISS) return false;
        return ProjectileUtil.getEntityHitResult(actor, from, end, new AABB(from, end).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable(), from.distanceToSqr(end) + 1e-5) == null;
    }

    private static boolean seen(Board board, Vec3 point) {
        if (!VIEW.testPoint((float) (point.x - camera.x), (float) (point.y - camera.y),
                (float) (point.z - camera.z)) || !clear(eye, point)) return false;
        if (camera.distanceToSqr(eye) < .0001) return true;
        // 第三人称还要从相机检查正面和遮挡，不能让玩家眼睛命中相机看不到的背面。
        return cameraFaces(board, frameYaw, point.x - camera.x, point.y - camera.y, point.z - camera.z)
                && clear(camera, point);
    }

    static boolean cameraFaces(Board b, float frame, double dx, double dy, double dz) {
        double ry = Math.toRadians(frame + b.rotY()), rx = Math.toRadians(b.rotX());
        return (Math.sin(ry) * dx + Math.cos(ry) * dz) * Math.cos(rx) - dy * Math.sin(rx) < 0;
    }

    private static ShanhaiHoloMenuHitTest.Hit ray(Vec3 direction) {
        return ShanhaiHoloMenuHitTest.raycastRows(boards, anchor.x, anchor.y, anchor.z, frameYaw,
                eye.x, eye.y, eye.z, direction.x, direction.y, direction.z);
    }

    // 主板与整行按钮只占一站；参数与切换项按实际格号落点。
    static int target(int mode, int row, int cell) {
        if (!rowVisible(mode, row)) return -1;
        if (mode == MODE_NONE || fullRow(mode, row)) return row * CELLS;
        return row * CELLS + cell;
    }

    private static int aim(Minecraft mc) {
        var hit = ray(look);
        if (hit == null || !rowVisible(frameMode, hit.index())) return -1;
        var other = mc.hitResult;
        if (other != null && other.getType() != HitResult.Type.MISS
                && eye.distanceTo(other.getLocation()) <= hit.distance() + 1e-5) return -1;
        if (!seen(boards[hit.index()], eye.add(look.scale(hit.distance() + .00001)))) return -1;
        return target(frameMode, hit.index(), cellOf(hit.localX()));
    }

    /** 键盘射向渲染矩形中心，再走同一套最近板、视口和世界遮挡判定。 */
    private static boolean visible(int id) {
        int row = id / CELLS, cell = id % CELLS;
        if (id < 0 || row >= boards.length || !rowVisible(frameMode, row)) return false;
        Board b = boards[row];
        double x = frameMode == MODE_NONE || fullRow(frameMode, row) ? 0
                : (cellLeftBu(cell) + CELL_W_BU * .5) * b.scale() * ShanhaiHoloMenuTuning.BLOCKS_PER_BU;
        double ry = Math.toRadians(b.rotY()), fy = Math.toRadians(frameYaw);
        double bx = b.x() + x * Math.cos(ry), bz = b.z() - x * Math.sin(ry);
        Vec3 point = anchor.add(bx * Math.cos(fy) + bz * Math.sin(fy), b.y(),
                bz * Math.cos(fy) - bx * Math.sin(fy));
        var hit = ray(point.subtract(eye));
        return hit != null && hit.index() == b.index() && id == target(frameMode, row, cellOf(hit.localX()))
                && seen(b, point);
    }

    static boolean boardEnabled(int index) {
        return ShanhaiHoloMenuBoards.isEnabled(index)
                && (!ShanhaiHoloMenuBoards.canOpenEditor(index)
                    || (!ShanhaiHoloMenuPending.isPending() && ShanhaiHoloMenuNetwork.isReady()));
    }

    static boolean actionEnabled(int mode, int row, int cell) {
        if (!rowVisible(mode, row)) return false;
        return switch (clickAction(mode, row, cell)) {
            case CLICK_NONE -> false;
            case CLICK_DIST_DOWN -> ShanhaiHoloMenuState.distance() > .80001f;
            case CLICK_DIST_UP -> ShanhaiHoloMenuState.distance() < 7.99999f;
            case CLICK_ADV_PREV -> advPage() > 0;
            case CLICK_ADV_NEXT -> advPage() + 1 < advPageCount();
            case CLICK_PARAM_DOWN -> ShanhaiHoloSurroundTuning.canNudge(advParamIndex(row), -1);
            case CLICK_PARAM_UP -> ShanhaiHoloSurroundTuning.canNudge(advParamIndex(row), 1);
            default -> true;
        };
    }

    private static boolean enabledAt(int id) {
        return id >= 0 && (frameMode == MODE_NONE ? boardEnabled(id / CELLS)
                : actionEnabled(frameMode, id / CELLS, id % CELLS));
    }

    private static int selected() {
        return frameMode == MODE_NONE ? ShanhaiHoloMenuState.focusBoard() * CELLS
                : target(frameMode, ShanhaiHoloMenuState.panelHoverRow(), ShanhaiHoloMenuState.panelHoverCell());
    }

    private static void focus(int id, boolean keyboard) {
        boolean announce = keyboard && id >= 0 && (!ShanhaiHoloMenuState.keyboardFocus() || id != selected());
        ShanhaiHoloMenuState.focus(id < 0 ? -1 : id / CELLS, id < 0 ? -1 : id % CELLS, keyboard);
        if (announce) {
            String text = ShanhaiHoloMenuRenderer.focusLabel(frameMode, id / CELLS, id % CELLS);
            Minecraft.getInstance().getNarrator().sayNow(Component.literal(text));
        }
    }

    /** 横向先移动一格、纵向找同列；整行按钮不重复停靠。 */
    static int move(int mode, int from, int delta, boolean vertical, java.util.function.IntPredicate allowed) {
        int column = from < 0 ? 0 : from % CELLS;
        int row = from < 0 ? (delta > 0 ? -1 : ROWS) : from / CELLS;
        if (!vertical && from >= 0 && mode != MODE_NONE && !fullRow(mode, row)) {
            for (int i = 1; i < CELLS; i++) {
                int next = row * CELLS + Math.floorMod(column + delta * i, CELLS);
                if (allowed.test(next)) return next;
            }
        }
        for (int i = 1; i <= ROWS; i++) {
            int next = Math.floorMod(row + delta * i, ROWS);
            if (!rowVisible(mode, next)) continue;
            int best = -1;
            for (int col = 0; col < CELLS; col++) {
                int id = target(mode, next, col);
                if (id % CELLS != col || best >= 0 && Math.abs(col - column) >= Math.abs(best % CELLS - column)) continue;
                if (allowed.test(id)) best = id;
            }
            if (best >= 0) return best;
        }
        return -1;
    }

    // SHCLIB and the knowledge book can both own the arrows. Do not steal a mapped key;
    // use one unbound pair for linear navigation, including controls on the next row.
    static int[] choosePair(java.util.function.IntPredicate free) {
        for (int[] pair : CYCLE_KEYS) if (free.test(pair[0]) && free.test(pair[1])) return pair;
        return null;
    }

    static int cycle(int mode, int from, int delta, java.util.function.IntPredicate allowed) {
        int n = ROWS * CELLS;
        if (from < 0) from = delta > 0 ? -1 : n;
        for (int i = 1; i <= n; i++) {
            int id = Math.floorMod(from + delta * i, n);
            if (id == target(mode, id / CELLS, id % CELLS) && allowed.test(id)) return id;
        }
        return -1;
    }

    private static boolean free(Minecraft mc, int key, int scan) {
        for (var mapping : mc.options.keyMappings) if (mapping.matches(key, scan)) return false;
        return true;
    }

    private static String keyName(int key) {
        return InputConstants.getKey(key, 0).getDisplayName().getString();
    }

    private static void resolveKeys(Minecraft mc) {
        int[] pair = choosePair(key -> free(mc, key, 0));
        prevKey = pair == null ? 0 : pair[0];
        nextKey = pair == null ? 0 : pair[1];
        enterKey = free(mc, GLFW.GLFW_KEY_ENTER, 0) ? GLFW.GLFW_KEY_ENTER
                : free(mc, GLFW.GLFW_KEY_KP_ENTER, 0) ? GLFW.GLFW_KEY_KP_ENTER : 0;
        backKey = free(mc, GLFW.GLFW_KEY_BACKSPACE, 0) ? GLFW.GLFW_KEY_BACKSPACE
                : nextKey != GLFW.GLFW_KEY_END && free(mc, GLFW.GLFW_KEY_END, 0) ? GLFW.GLFW_KEY_END : 0;
        pickHint = cycleHint = returnHint = Component.translatable("gt_shanhai.holo.hint.pick").getString();
        if (pair == null || enterKey == 0) return;
        String prev = keyName(prevKey), next = keyName(nextKey);
        pickHint = Component.translatable("gt_shanhai.holo.hint.start", prev, next).getString();
        cycleHint = Component.translatable("gt_shanhai.holo.hint.cycle", prev, next, keyName(enterKey)).getString();
        returnHint = backKey == 0 ? cycleHint : Component.translatable(
                "gt_shanhai.holo.hint.return", keyName(enterKey), keyName(backKey)).getString();
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS || event.getModifiers() != 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || !current(mc) || holding(actor) || !moduleAnywhere(actor)) return;
        int key = event.getKey();
        if (!free(mc, key, event.getScanCode())) return;
        if (backKey != 0 && key == backKey) {
            if (frameMode != MODE_NONE) back(true);
            else invalidate();
            return;
        }
        boolean enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
        boolean vertical = key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN;
        boolean linear = prevKey != 0 && (key == prevKey || key == nextKey);
        if (!linear && !enter && !vertical && key != GLFW.GLFW_KEY_LEFT && key != GLFW.GLFW_KEY_RIGHT) return;
        int id = selected();
        if (enter && ShanhaiHoloMenuState.keyboardFocus()) {
            if (enabledAt(id) && visible(id)) activate(mc, id, true);
            return;
        }
        if (ShanhaiHoloMenuState.keyboardFocus() || !enabledAt(id) || !visible(id)) {
            int step = key == prevKey || key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_UP ? -1 : 1;
            id = linear ? cycle(frameMode, id, step, n -> enabledAt(n) && visible(n))
                    : move(frameMode, id, step, vertical, n -> enabledAt(n) && visible(n));
        }
        if (id >= 0) {
            keyboardLook = look;
            focus(id, true);
        }
    }

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) return;
        Minecraft mc = Minecraft.getInstance();
        if (handleClick(mc, mc.player)) {
            // 只截走全息实际拥有的这一拍；不让同次右键再打开背后的箱子、放下方块。
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof LocalPlayer p) handleClick(Minecraft.getInstance(), p);
    }

    @SubscribeEvent
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        if (event.getEntity() instanceof LocalPlayer p) handleClick(Minecraft.getInstance(), p);
    }

    private static boolean handleClick(Minecraft mc, LocalPlayer p) {
        if (p == null || p != mc.player || mc.level == null || !p.isAlive() || mc.screen != null) return false;
        if (p.tickCount == handledTick || captured) return true;
        if (useWasDown || !mc.isWindowActive() || mc.getOverlay() != null) return false;
        boolean held = holding(p);
        boolean air = mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS;
        int id = current(mc) ? aim(mc) : -1;
        if (held) {
            if (ShanhaiHoloMenuInputRules.decide(true, true, air, id < 0 ? -1 : id / CELLS, id >= 0,
                    ShanhaiHoloMenuState.enabled()) != ShanhaiHoloMenuInputRules.ACT_TOGGLE_MENU) return false;
            setEnabled(!ShanhaiHoloMenuState.enabled());
            GTDishanhaiMod.LOGGER.info("{} holo_menu_toggled_by_item now={}", PREFIX, ShanhaiHoloMenuState.enabled());
        } else {
            if (id < 0 || !moduleAnywhere(p)) return false;
            keyboardLook = null;
            focus(id, false);
            if (enabledAt(id)) activate(mc, id, false);
        }
        captured = true;
        handledTick = p.tickCount;
        return true;
    }

    private static void back(boolean keyboard) {
        if (frameMode == MODE_ADVANCED) {
            navigate(MODE_SETTINGS, keyboard ? SETTINGS_ADV_ROW * CELLS : -1);
        } else {
            int board = frameMode == MODE_COMMAND ? ShanhaiHoloMenuBoards.COMMAND_INDEX
                    : ShanhaiHoloMenuBoards.SETTINGS_INDEX;
            navigate(MODE_NONE, keyboard ? board * CELLS : -1);
        }
    }

    private static void activate(Minecraft mc, int id, boolean keyboard) {
        ShanhaiHoloMenuAnim.press(id, System.nanoTime());
        int row = id / CELLS, cell = id % CELLS;
        if (frameMode == MODE_NONE) {
            int action = ShanhaiHoloMenuInputRules.decide(false, true, false, row, true, true);
            switch (action) {
                case ShanhaiHoloMenuInputRules.ACT_OPEN_EDITOR -> {
                    if (ShanhaiHoloMenuPending.begin(row, System.nanoTime())) {
                        ShanhaiHoloMenuNetwork.requestEditor(row);
                    }
                }
                case ShanhaiHoloMenuInputRules.ACT_OPEN_COMMAND ->
                        navigate(MODE_COMMAND, keyboard ? COMMAND_INPUT_ROW * CELLS : -1);
                case ShanhaiHoloMenuInputRules.ACT_OPEN_SETTINGS ->
                        navigate(MODE_SETTINGS, keyboard ? SETTINGS_DIST_ROW * CELLS
                                + (actionEnabled(MODE_SETTINGS, SETTINGS_DIST_ROW, 1) ? 1 : 3) : -1);
            }
            return;
        }
        int click = clickAction(frameMode, row, cell);
        switch (click) {
            case CLICK_CLOSE, CLICK_ADV_BACK -> back(keyboard);
            case CLICK_DIST_DOWN, CLICK_DIST_UP -> {
                float d = ShanhaiHoloMenuState.distance() + (click == CLICK_DIST_DOWN ? -DISTANCE_STEP : DISTANCE_STEP);
                ShanhaiHoloMenuState.setDistance(Math.round(d * 10000f) / 10000f);
                refocus(id, keyboard);
            }
            case CLICK_LAYOUT_RING -> ShanhaiHoloMenuState.setLayout(ShanhaiHoloMenuState.Layout.RING);
            case CLICK_LAYOUT_COLUMN -> ShanhaiHoloMenuState.setLayout(ShanhaiHoloMenuState.Layout.COLUMN);
            case CLICK_LAYOUT_ROW -> ShanhaiHoloMenuState.setLayout(ShanhaiHoloMenuState.Layout.ROW);
            case CLICK_CMD_TYPE -> {
                inputBlocked = false;
                mc.setScreen(new ShanhaiHoloCommandScreen(keyboard));
            }
            case CLICK_PRESET_OFF, CLICK_PRESET_WEAK, CLICK_PRESET_MID, CLICK_PRESET_STRONG ->
                    ShanhaiHoloSurround.setPreset(presetOfClick(click));
            case CLICK_ADV_OPEN -> {
                setAdvPage(0);
                navigate(MODE_ADVANCED, keyboard ? ADV_CELL_MINUS : -1);
            }
            case CLICK_ADV_PREV, CLICK_ADV_NEXT -> {
                flipAdvPage(click == CLICK_ADV_PREV ? -1 : 1);
                refocus(id, keyboard);
            }
            case CLICK_PARAM_DOWN, CLICK_PARAM_UP -> {
                ShanhaiHoloSurround.nudgeParam(advParamIndex(row), click == CLICK_PARAM_DOWN ? -1 : 1);
                refocus(id, keyboard);
            }
        }
    }

    private static void refocus(int id, boolean keyboard) {
        invalidate();
        if (!keyboard) return;
        // 到达边界时不把连续回车转送给反向调节或「返回」。
        if (enabledAt(id)) restore = id;
    }

    static String guidance() {
        Minecraft mc = Minecraft.getInstance();
        if (actor == null || boards == null) return "";
        String key;
        if (mc.screen instanceof ShanhaiHoloCommandScreen) key = commandArmed() ? "confirm" : "edit";
        else if (holding(actor)) key = "put_away";
        else if (ShanhaiHoloMenuState.keyboardFocus()) return frameMode == MODE_NONE ? cycleHint : returnHint;
        else return pickHint;
        return Component.translatable("gt_shanhai.holo.hint." + key).getString();
    }

    static String commandView() {
        return Minecraft.getInstance().screen instanceof ShanhaiHoloCommandScreen editor
                ? editor.windowText() : visibleCommandTail();
    }

    public static boolean commandArmed() {
        return previewShown;
    }

    static float confirmationLeft(long now) {
        return previewShown ? Math.clamp(1f - (now - reviewAt) / (float) CONFIRM_NANOS, 0, 1) : 0;
    }

    private static void status(String key, Object... args) {
        var message = Component.translatable("gt_shanhai.holo.command." + key, args);
        setLastResult(message.getString());
        if (actor != null) actor.displayClientMessage(message, true);
    }

    static void invalidInput() {
        cancelCommandConfirmation();
        status("invalid");
    }

    public static boolean submitCommand(String raw, String source) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ShanhaiHoloCommandScreen) || !current(mc) || inputBlocked
                || frameMode != MODE_COMMAND || holding(actor) || !moduleAnywhere(actor)
                || !visible(COMMAND_INPUT_ROW * CELLS) || !ShanhaiHoloMenuNetwork.isReady()) {
            cancelCommandConfirmation();
            status("unavailable");
            return false;
        }
        String cmd = raw == null ? "" : raw.trim();
        if (cmd.isEmpty() || cmd.equals("/") || !raw.equals(command())
                || !ShanhaiHoloCommandScreen.accepts(raw) || !java.nio.charset.StandardCharsets.UTF_8.newEncoder().canEncode(raw)) {
            invalidInput();
            return false;
        }
        long now = System.nanoTime();
        if (!COMMAND_CONFIRM.tap(cmd, now)) {
            reviewAt = now;
            previewShown = true;
            // The full command is already on the lens. Do not echo a clipped copy across
            // the hotbar, where it can cover the Back control or expose a private draft.
            Component message = Component.translatable("gt_shanhai.holo.command.review");
            setLastResult(message.getString());
            mc.getNarrator().sayNow(message);
            return false;
        }
        previewShown = false;
        ShanhaiHoloMenuNetwork.requestCommand(cmd);
        // 原有 C2S 没有专用回执。只提示去聊天栏看服务端消息，不伪造发送或执行成功。
        status("requested");
        GTDishanhaiMod.LOGGER.info("{} holo_cmd_submit src={} len={}", PREFIX, source, cmd.length());
        return true;
    }

    // Editing closes the review immediately. A stale hotbar cancellation would
    // contradict a subsequent preview opened before the old toast fades away.
    static void edited() {
        if (!previewShown) return;
        COMMAND_CONFIRM.cancel();
        previewShown = false;
        var message = Component.translatable("gt_shanhai.holo.command.cancelled");
        setLastResult(message.getString());
        Minecraft.getInstance().getNarrator().sayNow(message);
    }

    public static void cancelCommandConfirmation() {
        COMMAND_CONFIRM.cancel();
        if (previewShown) {
            previewShown = false;
            status("cancelled");
        }
    }

    static boolean editorOpen(Minecraft mc) {
        return mc.screen instanceof ModularUIGuiContainer gui && gui.modularUI != null
                && gui.modularUI.getFirstWidgetById("shanhai_recipe_editor") != null;
    }

    private static void resetScene() {
        actor = null;
        level = null;
        invalidate();
        cancelCommandConfirmation();
        ShanhaiHoloMenuPending.clear();
        ShanhaiHoloMenuState.setEnabled(false);
        ShanhaiHoloMenuAnim.resetScene();
        ShanhaiHoloOptics.release();
        ShanhaiHoloSurround.invalidateScene();
        captured = useWasDown = false;
        handledTick = Integer.MIN_VALUE;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        resetScene();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != actor || mc.level != level) {
            if (actor != null || level != null) resetScene();
            actor = mc.player;
            level = mc.level;
        }
        if (actor == null || level == null) return;
        if (!selfTestLogged) {
            selfTestLogged = true;
            logSelfTests();
        }
        useWasDown = mc.options.keyUse.isDown();
        if (!useWasDown) captured = false;
        if (ShanhaiHoloMenuState.enabled() && (!actor.isAlive() || !moduleAnywhere(actor))) {
            setEnabled(false);
        }
        if (ShanhaiHoloMenuPending.isPending()) {
            int reason = ShanhaiHoloMenuPending.onTick(editorOpen(mc), ShanhaiHoloMenuState.enabled(), System.nanoTime());
            if (reason == ShanhaiHoloMenuPending.REASON_TIMEOUT) {
                actor.displayClientMessage(Component.translatable("gt_shanhai.holo.editor.timeout"), true);
            }
            if (reason != ShanhaiHoloMenuPending.REASON_NONE) {
                GTDishanhaiMod.LOGGER.info("{} holo_loading_done reason={}", PREFIX, ShanhaiHoloMenuPending.reasonName(reason));
            }
        }
        if (!ShanhaiHoloMenuState.enabled() || !foreground(mc)) {
            invalidate();
            cancelCommandConfirmation();
        }
        if (mc.screen instanceof ShanhaiHoloCommandScreen screen) {
            if (!foreground(mc) || ShanhaiHoloMenuState.panelMode() != MODE_COMMAND || holding(actor)) screen.onClose();
            else if (inputBlocked) {
                // 编辑行离开视口或被挡住，就释放键盘而非盲输；投影与草稿保留。
                screen.onClose();
                status("obscured");
            } else if (previewShown && !COMMAND_CONFIRM.pending(System.nanoTime())) {
                previewShown = false;
                status("expired");
            }
        } else if (previewShown) cancelCommandConfirmation();
    }

    private static void logSelfTests() {
        GTDishanhaiMod.LOGGER.info("{} {}", PREFIX, ShanhaiHoloMenuInputRules.selfTestLine());
        GTDishanhaiMod.LOGGER.info("{} {}", PREFIX, ShanhaiHoloMenuHitTest.selfTestLine());
        GTDishanhaiMod.LOGGER.info("{} {}", PREFIX, ShanhaiHoloMenuPending.selfTestLine());
        GTDishanhaiMod.LOGGER.info("{} {}", PREFIX, ShanhaiHoloMenuPanel.selfTestLine());
        GTDishanhaiMod.LOGGER.info("{} {} module_id={}", PREFIX, ShanhaiHoloMenuNetwork.statsLine(), MODULE_ID);
    }
}
