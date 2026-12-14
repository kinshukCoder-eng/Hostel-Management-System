package com.hostel.model;

public class Person {
    protected String fullName;
    protected String phone;
    protected String email;

    public Person(String fullName, String phone, String email) {
        this.fullName = fullName;
        this.phone = phone;
        this.email = email;
    }

    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
}
