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
        assertEquals("bt_speaker", AudioOutputDevicePolicy.classifyBluetooth(
                "Battery Speaker", false, false, false, false, false));
    }

    @Test public void headsetAndTwsAreNotClassifiedAsSpeakers() {
        assertEquals("bt_headset", AudioOutputDevicePolicy.classifyBluetooth(
                "Office Headset", false, false, false, true, false));
        assertEquals("bt_tws", AudioOutputDevicePolicy.classifyBluetooth(
                "Galaxy Buds", false, false, false, false, false));
        assertFalse(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_headset"));
        assertFalse(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_tws"));
    }

    @Test public void eqMakeupGainTracksPositiveEqHeadroomAndCapsAtThreeDb() {
        int[] flat = {0,0,0,0,0};
        int[] cut = {-12,-2,-1,-6,-3};
        int[] bass = {6,4,0,-1,-2};
        int[] voice = {-2,0,4,3,-1};
        int[] boost = {12,12,12,12,12};
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, flat, false));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, cut, true));
        assertEquals(300, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, bass, false));
        assertEquals(200, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, voice, true));
        assertEquals(300, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, boost, false));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(false, bass, true));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, null, true));
        assertEquals(0, AudioOutputDevicePolicy.equalizerMakeupGainMb(true, new int[0], false));
    }

    @Test public void btAndNonBtRoutesShareTheSameEqHeadroomRule() {
        int[] curve = {5,3,-1,3,5};
        assertEquals(AudioOutputDevicePolicy.equalizerMakeupGainMb(true, curve, false),
                AudioOutputDevicePolicy.equalizerMakeupGainMb(true, curve, true));
    }

    @Test public void unknownOrInvalidPeripheralBatteryIsHidden() {
        assertFalse(AudioOutputDevicePolicy.hasBatteryLevel(-1));
        assertFalse(AudioOutputDevicePolicy.hasBatteryLevel(101));
        assertFalse(AudioOutputDevicePolicy.hasBatteryLevel(Integer.MIN_VALUE));
        assertTrue(AudioOutputDevicePolicy.hasBatteryLevel(0));
        assertTrue(AudioOutputDevicePolicy.hasBatteryLevel(1));
        assertTrue(AudioOutputDevicePolicy.hasBatteryLevel(100));
    }

    @Test public void bluetoothClassificationsRemainConsistent() {
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_salon"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_speaker"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_headset"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothType("bt_tws"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_salon"));
        assertTrue(AudioOutputDevicePolicy.isBluetoothSpeakerType("bt_speaker"));
    }
}
