package com.goldparser.io;

/** The two GOLD table file formats. They share one record encoding and differ in the integers' sign. */
public enum TableFormat {
    /** Compiled Grammar Table v1.0: signed 16-bit integers. */
    CGT(false),
    /** Enhanced Grammar Table v5.0: unsigned 16-bit integers. */
    EGT(true);

    /** Start of every GOLD table header. */
    public static final String HEADER_PREFIX = "GOLD Parser Tables";

    private final boolean unsignedIntegers;

    TableFormat(boolean unsignedIntegers) {
        this.unsignedIntegers = unsignedIntegers;
    }

    /** @return whether 16-bit integers are read as unsigned */
    public boolean unsignedIntegers() {
        return unsignedIntegers;
    }

    /**
     * @param header the header string of a table file
     * @return the format the header announces; headers of an unknown version are read as CGT
     */
    public static TableFormat fromHeader(String header) {
        return header.endsWith("5.0") ? EGT : CGT;
    }

    /**
     * @param header the header string of a file
     * @return whether it is a GOLD table header
     */
    public static boolean isGoldHeader(String header) {
        return header.startsWith(HEADER_PREFIX);
    }
}
