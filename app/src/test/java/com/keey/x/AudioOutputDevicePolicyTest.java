package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class AudioOutputDevicePolicyTest {
    @Test public void genericA2dpNameUsesBluetoothIconRatherThanGuessingHeadset() {
        assertEquals("bt", AudioOutputDevicePolicy.classifyBluetooth(
                "Audio Bluetooth", false, false, false, false, false));
    }

    @Test public void salonAndPortablePaSpeakersGetTheirOwnType() {
        assertEquals("bt_salon", AudioOutputDevicePolicy.classifyBluetooth(
                "Speaker Salon X", false, false, false, false, false));
        assertEquals("bt_salon", AudioOutputDevicePolicy.classifyBluetooth(
                "Portable PA System", false, false, false, false, false));
    }

    @Test public void commonBluetoothSpeakerHeadsetAndTwsAreDistinguished() {
        assertEquals("bt_speaker", AudioOutputDevicePolicy.classifyBluetooth(
                "JBL Charge", false, false, false, false, false));
        assertEquals("bt_speaker", AudioOutputDevicePolicy.classifyBluetooth(
                "Kisoni Q40 Mini", false, false, false, true, false));
        assertEquals("bt_headset", AudioOutputDevicePolicy.classifyBluetooth(
                "Office Headset", false, false, false, true, false));
        assertEquals("bt_tws", AudioOutputDevicePolicy.classifyBluetooth(
                "Galaxy Buds", false, false, false, false, false));
        assertEquals("bt_speaker", AudioOutputDevicePolicy.classifyBluetooth(
                "Unknown BLE audio", true, false, false, false, false));
    }

    @Test public void bluetoothSpeakerGainIsLimitedAndRouteSpecific() {
        assertEquals(300, AudioOutputDevicePolicy.bluetoothSpeakerGainMb(true, true));
        assertEquals(0, AudioOutputDevicePolicy.bluetoothSpeakerGainMb(false, true));
        assertEquals(0, AudioOutputDevicePolicy.bluetoothSpeakerGainMb(true, false));
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_salon"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_salon"));
        assertFalse(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_headset"));
    }
}
