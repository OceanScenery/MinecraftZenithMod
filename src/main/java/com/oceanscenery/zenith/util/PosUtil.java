package com.oceanscenery.zenith.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.oceanscenery.zenith.mod_class.entity.ZenithProjectile;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class PosUtil {
    public static Vector3 calPos(double distance, int progress, double angle) {
        double a = distance / 2;
        double b = Math.min(distance / 4, 10);
        double theta = Mth.PI - Mth.TWO_PI * (double) progress / ZenithProjectile.STAGE_COUNT;
        double z = a * Math.cos(theta) + a;
        double x = b * Math.sin(theta) * Math.cos(angle);
        double y = b * Math.sin(theta) * Math.sin(angle);
        return new Vector3(x, y, z);
    }

    public static Vector3 calPos(double distance, double theta, double angle) {
        double a = distance / 2;
        double b = Math.min(distance / 4, 10);
        theta = Mth.PI - theta;
        double z = a * Math.cos(theta) + a;
        double x = b * Math.sin(theta) * Math.cos(angle);
        double y = b * Math.sin(theta) * Math.sin(angle);
        return new Vector3(x, y, z);
    }

    public static Vector3 calCenPos(double distance, double theta, double angle) {
        double a = distance / 2;
        double b = Math.min(distance / 4, 10);
        theta = Mth.PI - theta;
        double z = a * Math.cos(theta);
        double x = b * Math.sin(theta) * Math.cos(angle);
        double y = b * Math.sin(theta) * Math.sin(angle);
        return new Vector3(x, y, z);
    }

    public static double getPolar(double processAngle, double distance) {
        double a = distance / 2;
        double b = Math.min(distance / 4, 10);
        return Math.atan2(b * Math.sin(processAngle), a * Math.cos(processAngle));
    }

    public static Rotation rotationFromDirection(Vec3 direction) {
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (horizontal < 1.0E-7 && Math.abs(direction.y) < 1.0E-7) {
            return new Rotation(0, 0);
        }
        double pitch = -Math.toDegrees(Math.atan2(direction.y, horizontal));
        double yaw = Math.toDegrees(Math.atan2(-direction.x, direction.z));
        return new Rotation(pitch, yaw);
    }

    public static class Rotation {

        public static final StreamCodec<ByteBuf, Rotation> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Rotation::getPitch,
            ByteBufCodecs.DOUBLE, Rotation::getYaw,
            Rotation::new
        );

        public static final Codec<Rotation> CODEC = Codec.DOUBLE.listOf().flatXmap(
            doubles -> {
                if (doubles.size() != 2) {
                    return DataResult.error(() -> ("Error Roration Data Size:" + doubles.size()));
                }
                return DataResult.success(new Rotation(doubles.get(0), doubles.get(1)));
            },
            rotation -> DataResult.success(List.of(rotation.pitch, rotation.yaw))
        );

        private double yaw;
        private double pitch;

        public Rotation() {
            this.yaw = 0;
            this.pitch = 0;
        }

        public Rotation(double pitch, double yaw) {
            this.pitch = pitch;
            this.yaw = yaw;
        }

        public double getPitch() {
            return pitch;
        }

        public double getYaw() {
            return yaw;
        }

        public void setPitch(double pitch) {
            this.pitch = pitch;
        }

        public void setYaw(double yaw) {
            this.yaw = yaw;
        }
    }
}
