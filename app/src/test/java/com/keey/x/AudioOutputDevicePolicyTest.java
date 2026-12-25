package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class AudioOutputDevicePolicyTest {
    @Test public void genericA2dpNameDoesNotGuessSpeakerOrHeadset() {
        assertEquals("bt", AudioOutputDevicePolicy.classifyBluetooth(
                "Audio Bluetooth", false, false, false, false, false));
    }

    @Test public void speakerAndSalonDeviceClassesAreRecognized() {
        assertEquals("bt_salon", AudioOutputDevicePolicy.classifyBluetooth(
                "Speaker Salon X", false, false, false, false, false));
        assertEquals("bt_salon", AudioOutputDevicePolicy.classifyBluetooth(
                "Portable PA System", false, false, false, false, false));
        assertEquals("bt_speaker", AudioOutputDevicePolicy.classifyBluetooth(
                "Unknown audio", false, false, true, false, false));
    }

    @Test public void headsetAndTwsAreNotClassifiedAsSpeakers() {
        assertEquals("bt_headset", AudioOutputDevicePolicy.classifyBluetooth(
                "Office Headset", false, false, false, true, false));
        assertEquals("bt_tws", AudioOutputDevicePolicy.classifyBluetooth(
                "Galaxy Buds", false, false, false, false, false));
        assertFalse(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_headset"));
        assertFalse(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_tws"));
    }

    @Test public void eqMakeupGainIsUniformPlusSixDbForEveryRoute() {
        int[] flat = {0,0,0,0,0};
        int[] cut = {-12,-12,-12,-12,-12};
        int[] boost = {12,12,12,12,12};
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, flat, false));
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, cut, true));
        assertEquals(600, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, boost, false));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(false, flat, true));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, null, true));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, new int[0], false));
    }

    @Test public void bluetoothClassificationsRemainConsistent() {
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_salon"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_tws"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_salon"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_speaker"));
    }
}
