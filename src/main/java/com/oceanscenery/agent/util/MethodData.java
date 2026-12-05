package com.oceanscenery.agent.util;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Arrays;
import java.util.Objects;

public record MethodData(String owner, String name, String srgName, String desc) {
    public static MethodData of(String owner, String name, String srg, String desc) {
        return new MethodData(owner, name, srg, desc);
    }

    public static MethodData of(String owner, String name, String srg, ParamType desc) {
        StringBuilder builder = new StringBuilder();
        builder.append("(");
        for (String arg : desc.params) {
            builder.append(arg);
        }
        builder.append(")");
        builder.append(desc.returnType);
        return new MethodData(owner, name, srg, builder.toString());
    }

    public boolean compareWith(MethodNode node) {
        if (node == null) {
            return false;
        }
        return (Objects.equals(this.name, node.name) || Objects.equals(this.srgName, node.name))
            && Objects.equals(this.desc, node.desc);
    }

    public boolean compareWith(StackWalker.StackFrame frame) {
        if (frame == null) {
            return false;
        }
        return (Objects.equals(this.name, frame.getMethodName()) || Objects.equals(this.srgName, frame.getMethodName()))
            && Objects.equals(this.desc, frame.getDescriptor());
    }

    public boolean compareWith(MethodInsnNode node) {
        if (node == null) {
            return false;
        }
        return (Objects.equals(this.name, node.name) || Objects.equals(this.srgName, node.name))
            && Objects.equals(this.desc, node.desc);
    }

    public boolean compareWith(Handle handle) {
        if (handle == null) {
            return false;
        }
        return (Objects.equals(this.name, handle.getName()) || Objects.equals(this.srgName, handle.getName()))
            && Objects.equals(this.desc, handle.getDesc());
    }

    public boolean nameEquals(String name) {
        if (name == null) {
            return false;
        }
        return Objects.equals(this.name, name) || Objects.equals(this.srgName, name);
    }

    public record ParamType(String[] params, String returnType) {
        public static final String VOID = "V";
        public static final String BOOL = "Z";
        public static final String INT = "I";
        public static final String DOUBLE = "D";
        public static final String FLOAT = "F";
        public static final String LONG = "J";
        public static final String BYTE = "B";

        public static String ofClass(String innerClassName) {
            return "L" + innerClassName + ";";
        }

        public static String ofArray(String type) {
            return "[" + type;
        }

        public static ParamType of(String... args) {
            int len = args.length;
            if (len == 0) {
                throw new IllegalStateException("Missing return value");
            }
            if (len == 1) {
                return new ParamType(new String[]{}, args[0]);
            }
            String[] p1 = Arrays.copyOfRange(args, 0, args.length - 1);
            return new ParamType(p1, args[args.length - 1]);
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof ParamType paramType)) {
                return false;
            }
            return Objects.deepEquals(params, paramType.params) && Objects.equals(returnType, paramType.returnType);
        }

        @Override
        public int hashCode() {
            return Objects.hash(Arrays.hashCode(params), returnType);
        }
    }

    public MethodInsnNode toCaller(int opcode, boolean isInterface) {
        return new MethodInsnNode(opcode, this.owner, this.name, this.desc, isInterface);
    }

    public MethodInsnNode toCaller(int opcode) {
        return toCaller(opcode, false);
    }

    public MethodInsnNode toStatic() {
        return toCaller(Opcodes.INVOKESTATIC);
    }
}
