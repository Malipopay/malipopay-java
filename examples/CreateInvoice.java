import tz.co.malipopay.Malipopay;

import java.util.List;
import java.util.Map;

/**
 * Example: make an invoice, and record a payment in cash.
 */
public class CreateInvoice {

    @SuppressWarnings("unchecked")
    public static void main(String[] args) {
        Malipopay client = new Malipopay("your-api-key");

        try {
            // The customer is saved by itself, by phone number
            Map<String, Object> invoice = (Map<String, Object>) client.invoices().create(Map.of(
                "type", "INVOICE",  // leave it out to make a draft
                "customer", Map.of(
                    "firstname", "Juma",
                    "lastname", "Bakari",
                    "phoneNumber", "255712345678"
                ),
                "items", List.of(
                    Map.of("name", "Website", "description", "Website development", "quantity", 1, "unit_price", 2000000, "tax_code", 1),
                    Map.of("name", "Hosting", "description", "Hosting, per month", "quantity", 12, "unit_price", 50000, "tax_code", 1)),
                "due_date", "2027-02-15",
                "notes", "Thank you for your business"
            )).getData();

            System.out.println("Invoice: " + invoice.get("invoice_no"));
            System.out.println("Total: " + invoice.get("total"));

            // The customer paid a part in cash
            client.invoices().recordPayment(Map.of(
                "invoice_no", invoice.get("invoice_no"),
                "amount", 500000,
                "channel", "CASH"
            ));
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
        }
    }
}
