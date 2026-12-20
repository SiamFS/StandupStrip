package com.siamcode.backend.service.demo;

import java.util.List;

/** The fixed identities of the demo team. The addresses are on a reserved domain and cannot receive mail. */
public final class DemoAccounts {

    /**
     * Shared password of every demo account. It is public on purpose (the login page fills it in);
     * demo users cannot change it, reset it or use it for anything that sends email.
     */
    public static final String PASSWORD = "demo1234";
    public static final String DOMAIN = "demo.example.com";
    public static final String TEAM_NAME = "Northwind Platform";
    public static final String TEAM_DESCRIPTION = "Demo team: a small platform squad shipping a billing dashboard.";

    public record Person(String key, String name, String email) {
    }

    public static final Person OWNER = new Person("maya", "Maya Chen", "maya.chen@demo.example.com");
    public static final Person MEMBER = new Person("arif", "Arif Rahman", "arif.rahman@demo.example.com");
    public static final List<Person> MEMBERS = List.of(MEMBER,
            new Person("priya", "Priya Nair", "priya.nair@demo.example.com"),
            new Person("daniel", "Daniel Okafor", "daniel.okafor@demo.example.com"),
            new Person("sofia", "Sofia Alvarez", "sofia.alvarez@demo.example.com"));

    private DemoAccounts() {
    }
}
