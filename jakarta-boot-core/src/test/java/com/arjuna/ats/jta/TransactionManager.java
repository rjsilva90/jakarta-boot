package com.arjuna.ats.jta;

import static org.mockito.Mockito.mock;

public class TransactionManager {
    public static jakarta.transaction.TransactionManager transactionManager() {
        return mock(jakarta.transaction.TransactionManager.class);
    }
}
