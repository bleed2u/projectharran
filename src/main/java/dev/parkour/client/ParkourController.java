package dev.parkour.client;

import dev.parkour.ParkourHolder;
import dev.parkour.ParkourMod;
import dev.parkour.ParkourState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import static dev.parkour.client.ParkourConfig.*;

public final class ParkourController {
    public static final ParkourController INSTANCE = new ParkourController();

    public ParkourState state = ParkourState.NONE;
    public int ticks;                 // сколько тиков в текущем состоянии
    public Probe.Ledge ledge;         // край, за который держимся
    public int wallSide;              // +1 стена слева, -1 справа
    public boolean running;
    /** Ускоренный бег (Ctrl) и усиленный прыжок вперёд. */
    public boolean boosting, leaping;
    private int leapAge;
    // перекладина
    public double swingAngle, swingVel;
    public Vec3d swingDir = Vec3d.ZERO;
    private SwingBars.Bar bar;
    private net.minecraft.util.math.BlockPos lastBar;
    private int lastBarCd;
    private double swingAlong;
    private Direction wallDirAbs;
    private Vec3d wallRunDir = Vec3d.ZERO;

    private Vec3d from, to;
    private Direction climbDir;
    private boolean forwardWas, groundWas;
    private int jumpBuffer, coyote, leapTimer, climbTicks;
    private double lastSpeed, airVy;
    private boolean runWas;
    private int rollWindow, rollCooldown;
    private double peakY;
    private Vec3d rollDir;
    private ClientPlayerEntity owner;
    private boolean over, jumpWas, slideWas;
    private double entrySpeed;
    private int duration, regrabDelay, lastWallSide;

    private void set(ClientPlayerEntity p, ParkourState next) {
        if (state != next) ticks = 0;
        if (next != ParkourState.NONE) boosting = false;
        state = next;
        ((ParkourHolder) p).parkour$setState(next);
        send(next);
    }

    private void send(ParkourState s) {
        if (!ClientPlayNetworking.canSend(ParkourMod.STATE_PACKET)) return;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(s.ordinal());
        ClientPlayNetworking.send(ParkourMod.STATE_PACKET, buf);
    }

    /** @return true, если движение обработано модом и ванильное не нужно. */
    public boolean travel(ClientPlayerEntity p) {
        if (owner != p) { // возрождение или смена мира: старое состояние недействительно
            owner = p;
            state = ParkourState.NONE;
            ledge = null;
            peakY = p.getY();
            rollWindow = 0;
            ticks = 0;
        }
        if (p.getAbilities().flying || p.isFallFlying() || p.isTouchingWater() || p.isInLava()
                || p.hasVehicle() || p.isClimbing() || p.isSpectator() || p.isSleeping()
                || p.hasStatusEffect(StatusEffects.LEVITATION)) {
            if (state != ParkourState.NONE) set(p, ParkourState.NONE);
            running = false;
            return false;
        }
        boolean jump = p.input.jumping;
        boolean jumpPressed = jump && !jumpWas;
        boolean slide = ParkourClient.slideKey.isPressed();
        boolean slidePressed = slide && !slideWas;
        jumpWas = jump;
        boolean forwardPressed = p.input.movementForward > 0 && !forwardWas;
        forwardWas = p.input.movementForward > 0;
        if (jumpPressed) jumpBuffer = 5; else if (jumpBuffer > 0) jumpBuffer--;
        if (p.isOnGround()) coyote = 5; else if (coyote > 0) coyote--;
        if (leapTimer > 0) leapTimer--;
        // кувырок: нажать бег (Shift) незадолго до удара о землю
        boolean run = ParkourClient.runKeyDown();
        if (rollWindow > 0) rollWindow--;
        if (rollCooldown > 0) rollCooldown--;
        if (run && !runWas && !p.isOnGround() && p.getVelocity().y < -0.1 && rollCooldown == 0) {
            rollWindow = ROLL_WINDOW;
            rollCooldown = 20; // спам клавишей не помогает
        }
        runWas = run;
        if (p.isOnGround() || state.offGround()) peakY = p.getY();
        else peakY = Math.max(peakY, p.getY());
        slideWas = slide;
        if (regrabDelay > 0) regrabDelay--;
        if (p.isOnGround()) lastWallSide = 0;
        ticks++;
        if (state.offGround()) {
            p.fallDistance = 0;
            send(state);
        }

        switch (state) {
            case VAULT, PULLUP -> tickVault(p);
            case CLIMB -> tickClimb(p, jumpPressed);
            case HANG -> tickHang(p, jumpPressed, forwardPressed, slide);
            case WALLRUN -> tickWallrun(p, jumpPressed);
            case SWING -> tickSwing(p, jumpPressed);
            case ROLL -> tickRoll(p);
            default -> tickFree(p, jumpPressed, slidePressed, slide);
        }
        if (p.isOnGround() && rollWindow > 0 && peakY - p.getY() > 3.0) startRoll(p);
        lastSpeed = p.getVelocity().horizontalLength();
        groundWas = p.isOnGround();
        p.updateLimbs(false);
        return true;
    }

    private void tickFree(ClientPlayerEntity p, boolean jumpPressed, boolean slidePressed, boolean slide) {
        float fwd = Math.signum(p.input.movementForward);
        float side = Math.signum(p.input.movementSideways);
        Vec3d v = p.getVelocity();
        double speed = v.horizontalLength();
        Direction dir = p.getHorizontalFacing();
        boolean ground = p.isOnGround();
        if (lastBarCd > 0) lastBarCd--;
        // перекладина: прыгнул так, что руки оказались у неё, - цепляемся
        if (state == ParkourState.NONE && !ground && !p.isSneaking() && v.y < 0.5) {
            SwingBars.Bar b = SwingBars.find(p, lastBarCd > 0 ? lastBar : null);
            if (b != null) {
                startSwing(p, b);
                return;
            }
        }
        running = ParkourClient.runHeld() && fwd > 0 && !p.isSneaking() && p.getHungerManager().getFoodLevel() > 6
                && !Stamina.I.exhausted;   // выдохся - бегать нельзя
        p.setSprinting(running);
        boosting = running && ground && ParkourClient.boostHeld() && Stamina.I.canAct() && state == ParkourState.NONE
                && v.horizontalLength() > 0.15;
        if (boosting) Stamina.I.drain(Stamina.DRAIN_BOOST);
        if (leaping) {
            leapAge++;
            if (ground && leapAge > 3) leaping = false;
        }

        // Препятствия: только по пробелу (нажатие чуть заранее тоже засчитывается)
        if (jumpBuffer > 0 && fwd > 0 && !p.isSneaking() && state != ParkourState.SLIDE) {
            Probe.Ledge low = Probe.find(p, dir, running ? 0.75 : 0.55, 0.65, 1.3);
            if (low != null && !isStair(p, low)) {
                jumpBuffer = 0;
                startVault(p, low, speed);
                return;
            }
            if (Probe.tallWall(p, dir, running ? 1.5 : 1.0)) {
                jumpBuffer = 0;
                ledge = null;
                climbDir = dir;
                climbTicks = 0;
                set(p, ParkourState.CLIMB);
                return;
            }
        }
        // ловим край в падении (после отпрыгивания из виса W не нужен)
        if (!ground && v.y < 0 && regrabDelay == 0 && (fwd > 0 || leapTimer > 0) && !p.isSneaking()) {
            Probe.Ledge high = Probe.find(p, dir, 0.45, 1.3, 2.0);
            if (high != null) { leapTimer = 0; grab(p, high); return; }
        }
        // прыжок сразу после схода с края
        if (jumpPressed && !ground && coyote > 0 && v.y <= 0 && state == ParkourState.NONE) {
            coyote = 0;
            v = new Vec3d(v.x, 0.42, v.z);
        }

        // Бег по стене
        if (!ground && (running || fwd > 0) && speed > 0.2 && v.y < 0.2 && v.y > -0.5) {
            int s = wallAt(p);
            if (s != 0 && s != lastWallSide) {
                wallSide = s;
                Direction f0 = p.getHorizontalFacing();
                wallDirAbs = s > 0 ? f0.rotateYCounterclockwise() : f0.rotateYClockwise();
                Vec3d hv = new Vec3d(v.x, 0, v.z);
                double nx0 = wallDirAbs.getOffsetX(), nz0 = wallDirAbs.getOffsetZ();
                double d0 = hv.x * nx0 + hv.z * nz0;
                Vec3d alongV = new Vec3d(hv.x - nx0 * d0, 0, hv.z - nz0 * d0);
                wallRunDir = alongV.lengthSquared() < 1e-4 ? Vec3d.fromPolar(0, p.getYaw()) : alongV.normalize();
                leaping = false;
                p.setVelocity(v.x, Math.max(v.y, 0.12), v.z);
                set(p, ParkourState.WALLRUN);
                return;
            }
        }

        // Подкат
        if (state == ParkourState.SLIDE) {
            boolean end = ticks > SLIDE_MAX_TICKS || speed < 0.1 || (!slide && ticks > 8) || jumpPressed;
            if (end) set(p, ParkourState.NONE);
        } else if (slidePressed && ground && speed > SLIDE_MIN_SPEED) {
            double boost = Math.max(speed * 1.2, SLIDE_BOOST) / speed;
            v = new Vec3d(v.x * boost, v.y, v.z * boost);
            set(p, ParkourState.SLIDE);
        }

        double yaw = Math.toRadians(p.getYaw());
        Vec3d forward = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3d left = new Vec3d(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3d wish = forward.multiply(fwd).add(left.multiply(side));
        if (wish.lengthSquared() > 1) wish = wish.normalize();

        double mult = p.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) / 0.1;
        if (p.isSprinting()) mult /= 1.3;
        double max = (boosting ? BOOST_SPEED : running ? RUN_SPEED : WALK_SPEED) * mult;
        if (p.isSneaking() || p.isCrawling()) max = 0.065 * mult;
        if (fwd < 0) max *= 0.75;
        if (p.isUsingItem()) max *= 0.4;

        Vec3d h = new Vec3d(v.x, 0, v.z);
        if (!ground) airVy = v.y;
        // усиленный прыжок: прыжок во время ускорения бросает вперёд по длинной дуге
        if (ground && v.y > 0.3 && state == ParkourState.NONE && ParkourClient.boostHeld() && running
                && !leaping && Stamina.I.canAct()) {
            Vec3d dirV = wish.lengthSquared() > 0 ? wish.normalize() : forward;
            h = dirV.multiply(LEAP_SPEED);
            v = new Vec3d(v.x, LEAP_UP, v.z);
            leaping = true;
            leapAge = 0;
            Stamina.I.spend(Stamina.COST_LEAP);
            CameraEffects.impulse(-3.5f);
        }
        // ванильный рывок при прыжке с разбега убираем
        if (ground && v.y > 0.3 && h.length() > Math.max(lastSpeed, max)) {
            h = h.normalize().multiply(Math.max(lastSpeed, max));
        }
        // приземление: без клавиш почти сразу останавливаемся
        if (ground && !groundWas && state == ParkourState.NONE) {
            if (wish.lengthSquared() == 0) h = h.multiply(0.2);
            else if (h.length() > max) h = h.normalize().multiply(max);
            if (airVy < -0.55 && state == ParkourState.NONE) h = h.multiply(0.55);   // тяжёлое приземление гасит скорость
        }
        if (state == ParkourState.SLIDE) {
            h = h.multiply(SLIDE_FRICTION).add(wish.multiply(0.004));
            if (p.getY() < p.prevY - 0.05) h = h.multiply(1.08); // разгон вниз по склону
        } else if (ground) {
            BlockPos below = BlockPos.ofFloored(p.getX(), p.getBoundingBox().minY - 0.5, p.getZ());
            float slip = p.getWorld().getBlockState(below).getBlock().getSlipperiness();
            double grip = slip > 0.6f ? 0.2 : 1.0; // лёд
            double rate = (wish.lengthSquared() > 0 ? ACCEL : BRAKE) * grip;
            if (h.dotProduct(wish) < 0) rate *= 2; // резкий разворот: упираемся ногами
            h = approach(h, wish.multiply(max), rate);
        } else if (wish.lengthSquared() > 0) {
            // в воздухе инерция сохраняется, управление слабое
            double cap = Math.max(h.length(), max);
            h = h.add(wish.multiply(AIR_CONTROL));
            if (h.length() > cap) h = h.normalize().multiply(cap);
        } else if (!leaping) {
            h = h.multiply(0.92);
        }
        if (h.length() > MAX_SPEED) h = h.normalize().multiply(MAX_SPEED);

        p.setVelocity(h.x, v.y, h.z);
        p.move(MovementType.SELF, p.getVelocity());
        Vec3d after = p.getVelocity();
        double gravity = after.y <= 0 && p.hasStatusEffect(StatusEffects.SLOW_FALLING) ? 0.01 : leaping && after.y < 0.1 ? 0.05 : 0.08;
        p.setVelocity(after.x, (after.y - gravity) * 0.98, after.z);
    }

    /** Ступеньки и лестницы проходятся обычным шагом, без перепрыга. */
    private static boolean isStair(ClientPlayerEntity p, Probe.Ledge l) {
        return Probe.fits(p, l.at(p.getPos(), -0.1, 0, p.getY() + 0.6), 1.0);
    }

    private static Vec3d approach(Vec3d cur, Vec3d target, double step) {
        Vec3d d = target.subtract(cur);
        return d.length() <= step ? target : cur.add(d.normalize().multiply(step));
    }

    private void startVault(ClientPlayerEntity p, Probe.Ledge l, double speed) {
        ledge = l;
        from = p.getPos();
        entrySpeed = Math.max(speed, 0.16);
        Vec3d far = l.at(from, 1.7, 0, from.y);
        // перепрыгиваем, если за блоком свободно; иначе залезаем на него
        over = running && Probe.fits(p, far, 1.8) && Probe.fits(p, l.at(from, 1.7, 0, l.top()), 1.5)
                && Probe.fits(p, l.at(from, 0.9, 0, l.top()), 1.5);
        to = over ? far : l.at(from, 0.4, 0, l.top());
        duration = over ? 9 : 8;
        set(p, ParkourState.VAULT);
    }

    private void tickVault(ClientPlayerEntity p) {
        double t = Math.min(1.0, (double) ticks / duration);
        double flat = over ? t : Math.pow(t, 1.6);
        double y;
        if (over) {
            double peak = ledge.top() + 0.15;
            if (t < 0.35) y = MathHelper.lerp(Math.sin(t / 0.35 * Math.PI / 2), from.y, peak);
            else if (t < 0.82) y = peak;
            else y = MathHelper.lerp((t - 0.82) / 0.18, peak, to.y);
        } else {
            y = MathHelper.lerp(Math.sin(Math.min(1, t / 0.65) * Math.PI / 2), from.y, to.y + 0.05);
        }
        Vec3d target = new Vec3d(MathHelper.lerp(flat, from.x, to.x), y, MathHelper.lerp(flat, from.z, to.z));
        p.setVelocity(target.subtract(p.getPos()));
        p.move(MovementType.SELF, p.getVelocity());
        if (t >= 1.0) {
            Direction d = ledge.dir();
            double exit = p.input.movementForward > 0 ? Math.min(entrySpeed, running ? RUN_SPEED : WALK_SPEED) : 0;
            p.setVelocity(d.getOffsetX() * exit, 0, d.getOffsetZ() * exit);
            lastSpeed = exit;
            set(p, ParkourState.NONE);
        }
    }

    private void startRoll(ClientPlayerEntity p) {
        rollWindow = 0;
        // пакет уходит раньше пакета о приземлении, поэтому сервер отменит урон
        if (ClientPlayNetworking.canSend(ParkourMod.ROLL_PACKET)) {
            ClientPlayNetworking.send(ParkourMod.ROLL_PACKET, PacketByteBufs.create());
        }
        rollDir = Vec3d.fromPolar(0, p.getYaw());
        set(p, ParkourState.ROLL);
    }

    private void tickRoll(ClientPlayerEntity p) {
        double speed = 0.3 * (1.0 - 0.4 * ticks / ROLL_TICKS);
        p.setVelocity(rollDir.x * speed, p.getVelocity().y, rollDir.z * speed);
        p.move(MovementType.SELF, p.getVelocity());
        p.setVelocity(p.getVelocity().x, (p.getVelocity().y - 0.08) * 0.98, p.getVelocity().z);
        if (ticks >= ROLL_TICKS) {
            if (p.input.movementForward <= 0) p.setVelocity(0, p.getVelocity().y, 0);
            set(p, ParkourState.NONE);
        }
    }

    private void tickClimb(ClientPlayerEntity p, boolean jumpPressed) {
        Direction dir = climbDir;
        boolean touching = Probe.wall(p, dir, 0.15);
        if (touching) climbTicks++;
        Probe.Ledge l = Probe.find(p, dir, 0.45, 1.3, 1.95);
        if (l != null) { grab(p, l); return; }
        boolean lost = !touching && (climbTicks > 0 || ticks > 9);
        if (lost || climbTicks > CLIMB_TICKS || p.input.movementForward <= 0) {
            regrabDelay = 4;
            set(p, ParkourState.NONE);
            return;
        }
        // сначала добегаем до стены, потом бежим по ней вверх
        double up = touching ? CLIMB_SPEED * (1.0 - 0.6 * climbTicks / CLIMB_TICKS) : 0.17;
        double ahead = touching ? 0.05 : 0.28;
        p.setVelocity(dir.getOffsetX() * ahead, up, dir.getOffsetZ() * ahead);
        p.move(MovementType.SELF, p.getVelocity());
    }

    private void grab(ClientPlayerEntity p, Probe.Ledge l) {
        ledge = l;
        p.setVelocity(Vec3d.ZERO);
        set(p, ParkourState.HANG);
    }

    private void tickHang(ClientPlayerEntity p, boolean jumpPressed, boolean forwardPressed, boolean slide) {
        Direction d = ledge.dir();
        float side = Math.signum(p.input.movementSideways);
        float lookOff = Math.abs(MathHelper.wrapDegrees(p.getYaw() - d.asRotation()));

        if (jumpPressed && lookOff > 100) {          // отпрыгнуть туда, куда смотрим
            Vec3d look = Vec3d.fromPolar(0, p.getYaw());
            p.setVelocity(look.x * 0.36, 0.45, look.z * 0.36);
            regrabDelay = 8;
            leapTimer = 30;
            jumpBuffer = 0;
            set(p, ParkourState.NONE);
            return;
        }
        if (slide || p.input.movementForward < 0) { // отпустить
            regrabDelay = 12;
            set(p, ParkourState.NONE);
            return;
        }
        if (ticks > 3 && lookOff <= 100 && (jumpPressed || forwardPressed)) { // залезть: W или пробел
            from = p.getPos();
            to = ledge.at(from, 0.4, 0, ledge.top());
            over = false;
            entrySpeed = 0;
            duration = 11;
            jumpBuffer = 0;
            set(p, ParkourState.PULLUP);
            return;
        }
        // перемещение вдоль края
        Vec3d next = ledge.at(p.getPos(), -0.31, side * SHIMMY_SPEED, ledge.top() - 1.68);
        Vec3d grip = ledge.at(next, 0.1, 0, ledge.top() - 0.05);
        boolean holds = !p.getWorld().isSpaceEmpty(p, new net.minecraft.util.math.Box(grip, grip).expand(0.04));
        if (!holds) next = ledge.at(p.getPos(), -0.31, 0, ledge.top() - 1.68);
        Vec3d delta = next.subtract(p.getPos());
        if (delta.length() > 0.2) delta = delta.normalize().multiply(0.2); // мягко подтягиваемся
        p.setVelocity(delta);
        p.move(MovementType.SELF, delta);

        // блок под руками сломали
        Vec3d here = ledge.at(p.getPos(), 0.1, 0, ledge.top() - 0.05);
        if (p.getWorld().isSpaceEmpty(p, new net.minecraft.util.math.Box(here, here).expand(0.04))) {
            set(p, ParkourState.NONE);
        }
    }

    private int wallAt(ClientPlayerEntity p) {
        Direction f = p.getHorizontalFacing();
        if (Probe.wall(p, f.rotateYCounterclockwise(), 0.3)) return 1;
        if (Probe.wall(p, f.rotateYClockwise(), 0.3)) return -1;
        return 0;
    }

    private void tickWallrun(ClientPlayerEntity p, boolean jumpPressed) {
        // направление и сторона стены запомнены при входе: поворот камеры бег не прерывает
        Direction wall = wallDirAbs;
        Vec3d v = p.getVelocity();
        if (wall == null) {
            set(p, ParkourState.NONE);
            return;
        }
        if (jumpPressed) {
            Vec3d look = Vec3d.fromPolar(0, p.getYaw());
            p.setVelocity(look.x * 0.3 - wall.getOffsetX() * 0.28, 0.44, look.z * 0.3 - wall.getOffsetZ() * 0.28);
            lastWallSide = 0;
            set(p, ParkourState.NONE);
            return;
        }
        if (ticks > WALLRUN_TICKS || p.isOnGround() || !Probe.wall(p, wall, 0.3) || p.isSneaking()) {
            lastWallSide = wallSide;
            set(p, ParkourState.NONE);
            return;
        }
        double nx = wall.getOffsetX(), nz = wall.getOffsetZ();
        Vec3d along = wallRunDir.multiply(RUN_SPEED);
        p.setVelocity(along.x + nx * 0.05, v.y - 0.012, along.z + nz * 0.05);
        p.move(MovementType.SELF, p.getVelocity());
    }

    // ---- Перекладина: маятник вокруг оси, руки наверху ----
    private static final double SWING_K = 0.045, SWING_DAMP = 0.992, SWING_PUMP = 0.010, SWING_MAX = 1.45, LAUNCH = 1.45;

    private void startSwing(ClientPlayerEntity p, SwingBars.Bar b) {
        Vec3d v = p.getVelocity();
        Vec3d perp = b.perp();
        double vp = v.x * perp.x + v.z * perp.z;
        Vec3d look = Vec3d.fromPolar(0, p.getYaw());
        double sign = Math.abs(vp) > 0.02 ? Math.signum(vp) : (look.x * perp.x + look.z * perp.z >= 0 ? 1 : -1);
        bar = b;
        swingDir = perp.multiply(sign);
        boolean x = b.axis() == net.minecraft.util.math.Direction.Axis.X;
        swingAlong = x ? p.getX() : p.getZ();
        double rel = ((x ? p.getZ() : p.getX()) - b.perpCenter()) * sign;
        swingAngle = Math.asin(MathHelper.clamp(rel / SwingBars.R, -0.6, 0.6));
        swingVel = MathHelper.clamp((v.x * swingDir.x + v.z * swingDir.z) / SwingBars.R, -0.05, 0.2);
        leaping = false;
        boosting = false;
        set(p, ParkourState.SWING);
    }

    private Vec3d swingTarget() {
        boolean x = bar.axis() == net.minecraft.util.math.Direction.Axis.X;
        double r = SwingBars.R;
        double off = r * Math.sin(swingAngle);
        double bx = x ? swingAlong : bar.perpCenter(), bz = x ? bar.perpCenter() : swingAlong;
        return new Vec3d(bx + swingDir.x * off, bar.y() - r * Math.cos(swingAngle), bz + swingDir.z * off);
    }

    private void tickSwing(ClientPlayerEntity p, boolean jumpPressed) {
        if (bar == null || !(p.getWorld().getBlockState(bar.pos()).getBlock() instanceof dev.parkour.block.SwingBarBlock)) {
            set(p, ParkourState.NONE);
            return;
        }
        float fwd = p.input.movementForward;
        // качаемся как маятник; W раскачивает, S гасит
        swingVel += -SWING_K * Math.sin(swingAngle) * 1.0;
        if (fwd > 0) swingVel += SWING_PUMP * (Math.abs(swingVel) < 0.01 ? 1 : Math.signum(swingVel));
        if (fwd < 0) swingVel *= 0.93;
        swingVel *= SWING_DAMP;
        swingAngle += swingVel;
        if (Math.abs(swingAngle) > SWING_MAX) {
            swingAngle = Math.signum(swingAngle) * SWING_MAX;
            swingVel *= -0.3;
        }

        // отпустить: пригнуться - просто упасть, прыжок - запуск по касательной
        if (jumpPressed) {
            double r = SwingBars.R;
            double vh = r * Math.cos(swingAngle) * swingVel * LAUNCH;
            double vy = r * Math.sin(swingAngle) * swingVel * LAUNCH;
            double hs = Math.max(Math.abs(vh), 0.0);
            double dirSign = vh >= 0 ? 1 : -1;
            if (hs < 0.25) hs = 0.25; // почти не качался: обычный прыжок с перекладины
            p.setVelocity(swingDir.x * hs * dirSign, vy + 0.22, swingDir.z * hs * dirSign);
            lastBar = bar.pos();
            lastBarCd = 10;
            leaping = true;
            leapAge = 0;
            CameraEffects.impulse(-3f);
            set(p, ParkourState.NONE);
            return;
        }
        if (p.isSneaking() || (p.isOnGround() && ticks > 6)) {
            lastBar = bar.pos();
            lastBarCd = 10;
            p.setVelocity(swingDir.x * swingVel * 0.5, 0, swingDir.z * swingVel * 0.5);
            set(p, ParkourState.NONE);
            return;
        }

        Vec3d delta = swingTarget().subtract(p.getPos());
        if (delta.length() > 0.6) delta = delta.normalize().multiply(0.6);
        p.setVelocity(delta);
        p.move(MovementType.SELF, delta);
        if (p.horizontalCollision || p.verticalCollision) { // упёрлись в стену или пол: отскок и пересчёт угла
            swingVel *= -0.35;
            boolean x = bar.axis() == net.minecraft.util.math.Direction.Axis.X;
            double rel = ((x ? p.getZ() : p.getX()) - bar.perpCenter()) * (swingDir.x + swingDir.z);
            swingAngle = Math.asin(MathHelper.clamp(rel / SwingBars.R, -1, 1));
        }
    }
}
