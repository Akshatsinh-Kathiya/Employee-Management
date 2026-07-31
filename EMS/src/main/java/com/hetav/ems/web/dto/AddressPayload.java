package com.hetav.ems.web.dto;

import com.hetav.ems.domain.Address;
import jakarta.validation.constraints.Size;

/** Address as it crosses the wire, in both directions. */
public record AddressPayload(
        @Size(max = 120, message = "Keep this under 120 characters.") String line1,
        @Size(max = 120, message = "Keep this under 120 characters.") String line2,
        @Size(max = 80, message = "Keep this under 80 characters.") String city,
        @Size(max = 80, message = "Keep this under 80 characters.") String state,
        @Size(max = 20, message = "Keep this under 20 characters.") String postalCode,
        @Size(max = 80, message = "Keep this under 80 characters.") String country
) {

    public static AddressPayload from(Address address) {
        if (address == null) {
            return null;
        }
        AddressPayload payload = new AddressPayload(address.getLine1(), address.getLine2(), address.getCity(),
                address.getState(), address.getPostalCode(), address.getCountry());
        // An address with nothing in it is noise in the response body; the UI
        // renders "not provided" from a null just as well.
        return payload.isEmpty() ? null : payload;
    }

    public Address toDomain() {
        return new Address(trim(line1), trim(line2), trim(city), trim(state), trim(postalCode), trim(country));
    }

    public boolean isEmpty() {
        return blank(line1) && blank(line2) && blank(city) && blank(state) && blank(postalCode) && blank(country);
    }

    /** Renders the parts that are present as one comma-separated line. */
    public String singleLine() {
        StringBuilder builder = new StringBuilder();
        for (String part : new String[]{line1, line2, city, state, postalCode, country}) {
            if (!blank(part)) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(part.strip());
            }
        }
        return builder.toString();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    /** Empty strings from an untouched form input are stored as null, not "". */
    private static String trim(String value) {
        return blank(value) ? null : value.strip();
    }
}
