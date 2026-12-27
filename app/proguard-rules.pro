# Keep enum values()/valueOf(String) used for SQLite & JSON serialization
-keepclassmembers enum org.lumina.ledger.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
