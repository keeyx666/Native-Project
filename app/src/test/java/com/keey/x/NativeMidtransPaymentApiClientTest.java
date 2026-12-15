package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeMidtransPaymentApiClientTest {
    @Test public void acceptsOnlyHttpsBackendOrigin() {
        NativeMidtransPaymentApiClient client = new NativeMidtransPaymentApiClient("https://api.example.test");
        assertNotNull(client);
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsHttpBackend() {
        new NativeMidtransPaymentApiClient("http://api.example.test");
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsBackendPath() {
        new NativeMidtransPaymentApiClient("https://api.example.test/v1");
    }
}
