package com.oceanscenery.zenith.util.scanner;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;

/**
 * 一个记录,用于标记实体加入世界时被添加到了什么容器里,以及容器是否位于数组里或者替换方式
 * @param getter 获取容器的方法
 * @param index 容器在数组里的索引(不在数组里为-1)
 * @param valueType 容器类型
 * @param replacement 替换方式(容器位于数组为null)
 */
record RegisterTable(MethodHandle getter, int index, Class<?> valueType, VarHandle replacement) {
}
