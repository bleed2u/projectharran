package dev.parkour.client;

import dev.parkour.melee.MeleeProfile;

/**
 * Автомат состояний боя: что делает игрок с оружием в руке. Работает по тикам (20 в секунду)
 * и ничего не знает про Minecraft: на вход кнопки, на выход события "ударить / толкнуть / бросить".
 *
 * <pre>
 *  ЛКМ клик                -> LIGHT (быстрый удар)
 *  ЛКМ держать, отпустить  -> CHARGE -> HEAVY (чем дольше держали, тем сильнее)
 *  ПКМ держать             -> BLOCK
 *  ПКМ держать + ЛКМ       -> SHOVE (толчок из блока)
 *  V                       -> THROW
 * </pre>
 */
public final class MeleeMachine {
    public enum State { IDLE, CHARGE, LIGHT, HEAVY, BLOCK, SHOVE, THROW }

    public static final int NONE = 0, E_LIGHT = 1, E_HEAVY = 2, E_SHOVE = 3, E_THROW = 4;

    public State state = State.IDLE;
    /** Тиков в текущем состоянии. */
    public int ticks;
    /** Сколько тиков удерживается ЛКМ в состоянии CHARGE. */
    public int chargeTicks;
    /** Заряд 0..1 у сильного удара. */
    public float charge;
    /** Номер варианта лёгкого удара 0..COMBO-1: серия идёт по кругу, после паузы начинается с первого. */
    public int combo;
    public static final int COMBO = 4;
    private int idleTicks = 100;
    /** Событие этого тика (NONE, если ничего). */
    public int event;

    private boolean attackWas;
    private int cooldown, buffer, shoveCooldown;

    public void reset() {
        state = State.IDLE;
        ticks = 0;
        chargeTicks = 0;
        event = NONE;
        cooldown = 0;
        buffer = 0;
        attackWas = false;
    }

    private void enter(State s) {
        state = s;
        ticks = 0;
    }

    public boolean attackingNow() {
        return state == State.LIGHT || state == State.HEAVY;
    }

    public void tick(MeleeProfile p, boolean attackDown, boolean useDown, boolean throwPressed) {
        event = NONE;
        ticks++;
        idleTicks = state == State.LIGHT || state == State.HEAVY ? 0 : idleTicks + 1;
        if (cooldown > 0) cooldown--;
        if (shoveCooldown > 0) shoveCooldown--;
        if (buffer > 0) buffer--;
        boolean attackPressed = attackDown && !attackWas;
        attackWas = attackDown;
        if (attackPressed) buffer = 4; // нажатие во время восстановления не теряется

        switch (state) {
            case IDLE -> {
                if (throwPressed) {
                    enter(State.THROW);
                } else if (useDown) {
                    enter(State.BLOCK);
                } else if (cooldown == 0 && (attackDown || buffer > 0)) {
                    if (attackDown) {
                        enter(State.CHARGE);
                        chargeTicks = 0;
                    } else { // клик, который успели отпустить во время восстановления
                        buffer = 0;
                        startLight();
                    }
                }
            }
            case CHARGE -> {
                if (throwPressed) {
                    enter(State.THROW);
                } else if (useDown) {
                    enter(State.BLOCK); // передумали бить
                } else if (attackDown) {
                    chargeTicks++;
                } else if (chargeTicks < p.holdThreshold) {
                    buffer = 0;
                    startLight();
                } else {
                    buffer = 0;
                    charge = MenuMath.clamp((chargeTicks - p.holdThreshold) / (float) Math.max(1, p.chargeFull - p.holdThreshold), 0f, 1f);
                    enter(State.HEAVY);
                }
            }
            case LIGHT -> {
                if (ticks == p.lightHit) event = E_LIGHT;
                if (ticks >= p.lightTicks) finishAttack(2);
            }
            case HEAVY -> {
                if (ticks == p.heavyHit) event = E_HEAVY;
                if (ticks >= p.heavyTicks) finishAttack(5);
            }
            case BLOCK -> {
                if (throwPressed) {
                    enter(State.THROW);
                } else if (!useDown) {
                    enter(State.IDLE);
                } else if (attackPressed && shoveCooldown == 0) {
                    buffer = 0;
                    shoveCooldown = MeleeProfile.SHOVE_COOLDOWN;
                    enter(State.SHOVE);
                }
            }
            case SHOVE -> {
                if (ticks == MeleeProfile.SHOVE_HIT) event = E_SHOVE;
                if (ticks >= MeleeProfile.SHOVE_TICKS) enter(useDown ? State.BLOCK : State.IDLE);
            }
            case THROW -> {
                if (ticks == MeleeProfile.THROW_RELEASE) event = E_THROW;
                if (ticks >= MeleeProfile.THROW_TICKS) enter(State.IDLE);
            }
        }
    }

    private void startLight() {
        combo = idleTicks > 14 ? 0 : (combo + 1) % COMBO;
        enter(State.LIGHT);
    }

    private void finishAttack(int recovery) {
        cooldown = recovery;
        enter(State.IDLE);
    }
}
