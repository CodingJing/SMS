package me.jing.smssend.qqmail.apifox;

import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class QQ_apifoxTest {
    @Test
    public void sendRejectsInvalidEmailBeforeNetwork() {
        assertThrows(IllegalArgumentException.class, () -> QQ_apifox.send(null));
        assertThrows(IllegalArgumentException.class, () -> QQ_apifox.send(""));
        assertThrows(IllegalArgumentException.class, () -> QQ_apifox.send("not-an-email"));
    }
}
