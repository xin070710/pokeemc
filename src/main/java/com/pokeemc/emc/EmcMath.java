package com.pokeemc.emc;

/**
 * EMC/PKM 算术：全部使用精确运算，溢出时失败而不是回绕成负数。
 * 交易所出售、批量购买与价值查询共用这一层，避免各处自行 {@code unit * count}。
 */
public final class EmcMath {

    private EmcMath() {
    }

    /** {@code unit * count}；count 必须为正，unit 必须非负。溢出抛 {@link ArithmeticException}。 */
    public static long multiplyExact(long unitValue, int count) {
        if (unitValue < 0) {
            throw new IllegalArgumentException("unitValue must be >= 0");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("count must be > 0");
        }
        return Math.multiplyExact(unitValue, (long) count);
    }

    /** 饱和乘法：溢出时返回 {@link Long#MAX_VALUE}，供展示层使用。 */
    public static long multiplySaturating(long unitValue, int count) {
        try {
            return multiplyExact(unitValue, count);
        } catch (ArithmeticException overflow) {
            return Long.MAX_VALUE;
        }
    }

    public static long addExact(long left, long right) {
        return Math.addExact(left, right);
    }

    /** 卖价不得高于买价，否则会出现买进再卖出的套利。无买价时只要求卖价非负。 */
    public static boolean sellNotAboveBuy(long buyPrice, long sellPrice) {
        if (sellPrice < 0 || buyPrice < 0) {
            return false;
        }
        return buyPrice == 0 || sellPrice <= buyPrice;
    }
}
