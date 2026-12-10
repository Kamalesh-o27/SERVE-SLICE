import java.util.Arrays;
import java.util.List;

public final class PizzaData {
    private PizzaData() {}

    public static final double GST_RATE = 0.05;

    public enum OrderStatus {
        PENDING("Pending", "Waiting for kitchen confirmation"),
        ACCEPTED("Accepted", "Order accepted by kitchen"),
        PREPARING("Preparing", "Chef is baking your pizza"),
        READY("Ready", "Fresh out of the oven and ready!"),
        COMPLETED("Completed", "Order completed"),
        DECLINED("Declined", "Order declined by kitchen");

        private final String label;
        private final String customerMessage;

        OrderStatus(String label, String customerMessage) {
            this.label = label;
            this.customerMessage = customerMessage;
        }

        public String label() {
            return label;
        }

        public String customerMessage() {
            return customerMessage;
        }

        public boolean isTerminal() {
            return this == COMPLETED || this == DECLINED;
        }

        public boolean isInProgress() {
            return this == ACCEPTED || this == PREPARING || this == READY;
        }

        public static OrderStatus fromRow(String rawStatus, boolean accepted, boolean declined) {
            if (rawStatus != null && !rawStatus.trim().isEmpty()) {
                try {
                    return OrderStatus.valueOf(rawStatus.trim().toUpperCase());
                } catch (IllegalArgumentException ignored) {
                    // Fall back to legacy flags below.
                }
            }
            if (declined) return DECLINED;
            if (accepted) return ACCEPTED;
            return PENDING;
        }
    }

    public static final List<String> PIZZAS = Arrays.asList(
        "Margherita", "Farmhouse", "Paneer Tikka", "Cheese Burst",
        "Veggie Delight", "Corn & Cheese"
    );

    public static final List<String> SIZES = Arrays.asList(
        "Regular", "Medium", "Large"
    );

    public static final List<String> CRUSTS = Arrays.asList(
        "Classic Hand-Tossed", "Thin Crust", "Wheat Crust", "Cheese Burst"
    );

    public static final List<String> TOPPINGS = Arrays.asList(
        "Extra Cheese", "Olives", "Jalapenos", "Mushrooms", "Sweet Corn", "Capsicum"
    );

    public static double basePrice(String pizza) {
        switch (pizza) {
            case "Margherita": return 149.00;
            case "Farmhouse": return 229.00;
            case "Paneer Tikka": return 249.00;
            case "Cheese Burst": return 279.00;
            case "Veggie Delight": return 199.00;
            case "Corn & Cheese": return 189.00;
            default: return 149.00;
        }
    }

    public static String pizzaTagline(String pizza) {
        switch (pizza) {
            case "Margherita": return "Classic basil & mozzarella";
            case "Farmhouse": return "Onion, tomato, crisp capsicum";
            case "Paneer Tikka": return "Spiced paneer & red paprika";
            case "Cheese Burst": return "Molten liquid cheese core";
            case "Veggie Delight": return "Garden fresh crunchy veggies";
            case "Corn & Cheese": return "Golden sweet corn & cheddar";
            default: return "Handcrafted stone-baked";
        }
    }

    public static double sizeSurcharge(String size) {
        if (size == null) return 0.00;
        switch (size) {
            case "Medium": return 70.00;
            case "Large": return 140.00;
            default: return 0.00;
        }
    }

    public static double crustSurcharge(String crust) {
        if (crust == null) return 0.00;
        switch (crust) {
            case "Thin Crust": return 25.00;
            case "Wheat Crust": return 30.00;
            case "Cheese Burst": return 75.00;
            default: return 0.00;
        }
    }

    public static double toppingPrice(String topping) {
        switch (topping) {
            case "Extra Cheese": return 35.00;
            case "Olives": return 25.00;
            case "Jalapenos": return 20.00;
            case "Mushrooms": return 25.00;
            case "Sweet Corn": return 20.00;
            case "Capsicum": return 15.00;
            default: return 0.00;
        }
    }

    public static double calculatePromoDiscount(String code, double subtotal) {
        if (code == null || subtotal <= 0) return 0.00;
        String normalized = code.trim().toUpperCase();
        switch (normalized) {
            case "SLICE10":
                return Math.round(subtotal * 0.10 * 100.0) / 100.0;
            case "WELCOME50":
                return subtotal >= 300.0 ? 50.00 : 0.00;
            case "FEAST100":
                return subtotal >= 700.0 ? 100.00 : 0.00;
            default:
                return 0.00;
        }
    }

    public static String validatePromoMessage(String code, double subtotal) {
        if (code == null || code.trim().isEmpty()) return "";
        String normalized = code.trim().toUpperCase();
        switch (normalized) {
            case "SLICE10":
                return "SLICE10 applied (10% off)";
            case "WELCOME50":
                return subtotal >= 300.0
                    ? "WELCOME50 applied (₹50 off)"
                    : "WELCOME50 requires subtotal ≥ ₹300";
            case "FEAST100":
                return subtotal >= 700.0
                    ? "FEAST100 applied (₹100 off)"
                    : "FEAST100 requires subtotal ≥ ₹700";
            default:
                return "Invalid code (try SLICE10, WELCOME50, FEAST100)";
        }
    }
}
