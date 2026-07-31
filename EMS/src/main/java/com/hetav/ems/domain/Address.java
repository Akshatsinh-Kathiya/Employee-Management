package com.hetav.ems.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.Size;

/**
 * Postal address, embedded into {@code employees} rather than normalised into
 * its own table: an employee has exactly one address, it is never shared, and
 * it is never queried independently, so a join would cost more than it saves.
 */
@Embeddable
public class Address {

    @Size(max = 120)
    @Column(name = "address_line1", length = 120)
    private String line1;

    @Size(max = 120)
    @Column(name = "address_line2", length = 120)
    private String line2;

    @Size(max = 80)
    @Column(name = "city", length = 80)
    private String city;

    @Size(max = 80)
    @Column(name = "state", length = 80)
    private String state;

    @Size(max = 20)
    @Column(name = "postal_code", length = 20)
    private String postalCode;

    @Size(max = 80)
    @Column(name = "country", length = 80)
    private String country;

    protected Address() {
        // for JPA
    }

    public Address(String line1, String line2, String city, String state, String postalCode, String country) {
        this.line1 = line1;
        this.line2 = line2;
        this.city = city;
        this.state = state;
        this.postalCode = postalCode;
        this.country = country;
    }

    public static Address empty() {
        return new Address(null, null, null, null, null, null);
    }

    public String getLine1() {
        return line1;
    }

    public String getLine2() {
        return line2;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public String getCountry() {
        return country;
    }
}
