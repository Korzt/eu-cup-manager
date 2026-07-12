package com.eucup.model.enums;

public enum Formation {
    F_4_3_3("4-3-3"),
    F_4_4_2("4-4-2"),
    F_3_5_2("3-5-2"),
    F_4_2_3_1("4-2-3-1"),
    F_5_3_2("5-3-2"),
    F_4_1_4_1("4-1-4-1");

    private final String display;

    Formation(String display) {
        this.display = display;
    }

    public String getDisplay() {
        return display;
    }

    public static Formation fromString(String s) {
        for (Formation f : values()) {
            if (f.display.equals(s) || f.name().equals(s)) {
                return f;
            }
        }
        throw new IllegalArgumentException("Invalid formation: " + s);
    }
}
