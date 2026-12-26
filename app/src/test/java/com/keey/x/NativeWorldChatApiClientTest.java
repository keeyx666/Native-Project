package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeWorldChatApiClientTest {
    @Test public void onlyPublicRoomsAndValidServerCursorsAreUsed() {
        assertEquals("/v1/chat/messages?room=global&after_id=0",
                NativeWorldChatApiClient.messagesPath("global", 0));
        assertEquals("/v1/chat/messages?room=indonesia&after_id=999999999999999",
                NativeWorldChatApiClient.messagesPath("indonesia", 999999999999999L));
        for (String room : new String[]{null, "", "private", "global&limit=2"}) {
            try {
                NativeWorldChatApiClient.messagesPath(room, 1);
                fail("Invalid room accepted");
            } catch (IllegalArgumentException expected) {}
        }
        for (long cursor : new long[]{-1L, 1000000000000000L}) {
            try {
                NativeWorldChatApiClient.messagesPath("global", cursor);
                fail("Invalid cursor accepted");
            } catch (IllegalArgumentException expected) {}
        }
    }

    @Test public void appealsValidateTrimmedLength() throws Exception {
        assertEquals("0123456789", NativeWorldChatApiClient.appealReason(" 0123456789 "));
        String limit = new String(new char[500]).replace((char) 0, 'a');
        assertEquals(limit, NativeWorldChatApiClient.appealReason(limit));
        for (String input : new String[]{null, "", " 123456789 ", "😀😀😀😀😀", "0123456789\u007f", limit + "a"}) {
            try {
                NativeWorldChatApiClient.appealReason(input);
                fail("Invalid appeal accepted");
            } catch (NativeWorldChatApiClient.ChatError expected) {}
        }
    }
}
