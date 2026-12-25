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

    @Test public void eqMakeupUsesSameSixDbCeilingOnEveryOutputRoute() {
        int[] strongCut = {-12,-12,-12,-12,-12};
        int[] strongBoost = {12,12,12,12,12};
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, strongCut, false));
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, strongCut, true));
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, strongBoost, false));
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, strongBoost, true));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(true,
                new int[]{0,0,0,0,0}, false));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(false, strongCut, true));
    }

    @Test public void partialEqAdjustmentsScaleUpToSixDbOnEveryRoute() {
        int[] moderate = {-6,-6,-6,-6,-6};
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, moderate, false));
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, moderate, true));
    }

    @Test public void bluetoothSpeakerGainIsLimitedAndRouteSpecific() {
        assertEquals(600, AudioOutputDevicePolicy.bluetoothSpeakerGainMb(true, true));
        assertEquals(0, AudioOutputDevicePolicy.bluetoothSpeakerGainMb(false, true));
        assertEquals(0, AudioOutputDevicePolicy.bluetoothSpeakerGainMb(true, false));
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_salon"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_salon"));
        assertFalse(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_headset"));
    }
}
