package com.flickcalc.app;

/** Unit tables. Each factor is the size of one unit in the category's base unit. */
public final class Units {

    public static final class Category {
        public final String name;
        public final String[] units;
        final double[] factor;
        final double[] offset;
        public final int from, to;

        Category(String name, int from, int to, Object... pairs) {
            this.name = name;
            this.from = from;
            this.to = to;
            units = new String[pairs.length / 2];
            factor = new double[units.length];
            offset = new double[units.length];
            for (int i = 0; i < units.length; i++) {
                units[i] = (String) pairs[2 * i];
                factor[i] = ((Number) pairs[2 * i + 1]).doubleValue();
            }
        }

        Category offsets(double... values) {
            System.arraycopy(values, 0, offset, 0, values.length);
            return this;
        }
    }

    public static final Category[] ALL = {
        new Category("Length", 5, 6, "Nanometre", 1e-9, "Micrometre", 1e-6, "Millimetre", 1e-3,
            "Centimetre", 0.01, "Kilometre", 1000, "Metre", 1, "Foot", 0.3048, "Inch", 0.0254,
            "Yard", 0.9144, "Mile", 1609.344, "Nautical mile", 1852, "Light-year", 9.4607304725808e15),
        new Category("Area", 0, 1, "Square metre", 1, "Square foot", 0.09290304,
            "Square centimetre", 1e-4, "Square inch", 0.00064516, "Square yard", 0.83612736,
            "Acre", 4046.8564224, "Hectare", 1e4, "Square kilometre", 1e6,
            "Square mile", 2589988.110336),
        new Category("Volume", 0, 4, "Litre", 1, "Millilitre", 1e-3, "Cubic metre", 1000,
            "Cubic foot", 28.316846592, "Gallon (US)", 3.785411784, "Gallon (UK)", 4.54609,
            "Cup (US)", 0.2365882365, "Fluid ounce (US)", 0.0295735295625,
            "Tablespoon (US)", 0.01478676478125, "Teaspoon (US)", 0.00492892159375,
            "Pint (US)", 0.473176473, "Pint (UK)", 0.56826125),
        new Category("Mass", 0, 2, "Kilogram", 1, "Gram", 1e-3, "Pound", 0.45359237,
            "Ounce", 0.028349523125, "Milligram", 1e-6, "Tonne", 1000, "Stone", 6.35029318,
            "Carat", 2e-4),
        // base = kelvin; value_in_base = (value + offset) * factor
        new Category("Temperature", 0, 1, "Celsius", 1, "Fahrenheit", 5.0 / 9, "Kelvin", 1,
            "Rankine", 5.0 / 9).offsets(273.15, 459.67, 0, 0),
        new Category("Speed", 1, 2, "Metre per second", 1, "Kilometre per hour", 1 / 3.6,
            "Mile per hour", 0.44704, "Knot", 1852.0 / 3600, "Foot per second", 0.3048),
        new Category("Time", 2, 1, "Second", 1, "Minute", 60, "Hour", 3600, "Millisecond", 1e-3,
            "Day", 86400, "Week", 604800, "Month (average)", 2629800, "Year (Julian)", 31557600),
        new Category("Data", 3, 2, "Byte", 1, "Kilobyte", 1e3, "Megabyte", 1e6, "Gigabyte", 1e9,
            "Terabyte", 1e12, "Kibibyte", 1024, "Mebibyte", 1048576, "Gibibyte", 1073741824,
            "Tebibyte", 1099511627776.0, "Bit", 0.125, "Megabit", 125000, "Gigabit", 125000000),
        new Category("Data rate", 1, 3, "Kbps", 1e3, "Mbps", 1e6, "Gbps", 1e9, "MB/s", 8e6,
            "MiB/s", 8388608, "bps", 1),
        new Category("Pressure", 1, 2, "Pascal", 1, "Bar", 1e5, "PSI", 6894.757293168,
            "Kilopascal", 1000, "Atmosphere", 101325, "mmHg", 133.322387415, "inHg", 3386.389),
        new Category("Energy", 0, 2, "Joule", 1, "Kilojoule", 1000, "Kilocalorie", 4184,
            "Calorie", 4.184, "Watt-hour", 3600, "Kilowatt-hour", 3.6e6, "BTU", 1055.05585262),
        new Category("Power", 1, 2, "Watt", 1, "Kilowatt", 1000, "Horsepower", 745.69987158227,
            "Megawatt", 1e6, "Metric horsepower", 735.49875),
        new Category("Angle", 0, 1, "Degree", Math.PI / 180, "Radian", 1, "Gradian", Math.PI / 200,
            "Turn", 2 * Math.PI, "Arcminute", Math.PI / 10800, "Arcsecond", Math.PI / 648000),
        new Category("Force", 0, 2, "Newton", 1, "Kilonewton", 1000, "Pound-force", 4.4482216152605,
            "Kilogram-force", 9.80665, "Dyne", 1e-5),
        new Category("Torque", 0, 1, "Newton metre", 1, "Pound-foot", 1.3558179483314,
            "Pound-inch", 0.11298482902762, "Kilogram-force metre", 9.80665),
        new Category("Density", 0, 2, "Kilogram per m³", 1, "Gram per cm³", 1000,
            "Pound per ft³", 16.018463373960),
        new Category("Frequency", 1, 0, "Hertz", 1, "Kilohertz", 1e3, "Megahertz", 1e6,
            "Gigahertz", 1e9, "RPM", 1.0 / 60),
    };

    private Units() {}

    public static double convert(Category c, double value, int from, int to) {
        if (from == to) return value;
        double base = (value + c.offset[from]) * c.factor[from];
        double result = base / c.factor[to] - c.offset[to];
        // Temperature offsets leave dust such as 32 F = 5.7E-14 C.
        return Math.abs(result) < 1e-10 && c.offset[0] != 0 ? 0 : result;
    }
}
