package com.arjuna.ats.jta.common;

public class jtaPropertyManager {
    public static class JTAEnvironmentBean {
        public void setTransactionManagerClassName(String name) {}
        public void setUserTransactionClassName(String name) {}
        public void setTransactionSynchronizationRegistryClassName(String name) {}
        public void setTransactionManagerJNDIContext(String name) {}
        public void setTransactionSynchronizationRegistryJNDIContext(String name) {}
    }

    public static JTAEnvironmentBean getJTAEnvironmentBean() {
        return new JTAEnvironmentBean();
    }
}
