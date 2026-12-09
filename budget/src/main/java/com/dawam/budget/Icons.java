package com.dawam.budget;

/** تحويل أسماء الأيقونات وفهارس الألوان إلى موارد */
final class Icons {
    private Icons() {
    }

    static final int[] COLORS = {R.color.t_green, R.color.t_orange, R.color.t_blue, R.color.t_purple, R.color.t_red,
            R.color.t_amber, R.color.t_teal, R.color.t_indigo, R.color.t_slate};

    static int color(int index) {
        return COLORS[Math.floorMod(index, COLORS.length)];
    }

    static int icon(String name) {
        if (name == null) return R.drawable.ic_dots;
        switch (name) {
            case "cart": return R.drawable.ic_cart;
            case "cup": return R.drawable.ic_cup;
            case "fuel": return R.drawable.ic_fuel;
            case "bolt": return R.drawable.ic_bolt;
            case "car": return R.drawable.ic_car;
            case "home": return R.drawable.ic_home;
            case "heart": return R.drawable.ic_heart;
            case "bag": return R.drawable.ic_bag;
            case "family": return R.drawable.ic_family;
            case "hand": return R.drawable.ic_receipt;
            case "gift": return R.drawable.ic_gift;
            case "book": return R.drawable.ic_book;
            case "plane": return R.drawable.ic_plane;
            case "phone": return R.drawable.ic_phone;
            case "wallet": return R.drawable.ic_wallet;
            case "goal": return R.drawable.ic_goal;
            case "repeat": return R.drawable.ic_repeat;
            case "money": return R.drawable.ic_money;
            default: return R.drawable.ic_dots;
        }
    }
}
