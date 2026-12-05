package me.jing.smssend.qqmail.kkj;

import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class QQ_kkjTest {
    @Test
    public void sendRejectsInvalidEmailBeforeNetwork() {
        assertThrows(IllegalArgumentException.class, () -> QQ_kkj.send(null));
        assertThrows(IllegalArgumentException.class, () -> QQ_kkj.send(""));
        assertThrows(IllegalArgumentException.class, () -> QQ_kkj.send("not-an-email"));
    }
}
