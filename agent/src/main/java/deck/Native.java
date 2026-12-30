package deck;

import com.sun.jna.platform.win32.*;
import com.sun.jna.platform.win32.WinUser.INPUT;
import java.util.*;

/** The only Windows-specific code. */
final class Native {
    private static final int KEY_UP = 0x2, UNICODE = 0x4, EXTENDED = 0x1;

    static void chord(List<Integer> keys) {
        List<int[]> events = new ArrayList<>();
        for (int k : keys) events.add(new int[] {k, 0, flags(k)});
        for (int i = keys.size() - 1; i >= 0; i--) events.add(new int[] {keys.get(i), 0, flags(keys.get(i)) | KEY_UP});
        send(events);
    }

    static void type(String text) {
        List<int[]> events = new ArrayList<>();
        for (char c : text.replace("\r\n", "\n").toCharArray()) {
            if (c == '\n') { events.add(new int[] {13, 0, 0}); events.add(new int[] {13, 0, KEY_UP}); continue; }
            events.add(new int[] {0, c, UNICODE});
            events.add(new int[] {0, c, UNICODE | KEY_UP});
        }
        send(events);
    }

    static void open(String target, String args) {
        int result = Shell32.INSTANCE.ShellExecute(null, "open", target, args, null, WinUser.SW_SHOWNORMAL).intValue();
        if (result <= 32) throw new IllegalStateException("Windows could not open " + target);
    }

    private static int flags(int key) {
        return (key >= 33 && key <= 46) || key == 91 || (key >= 0xAD && key <= 0xB3) ? EXTENDED : 0;
    }

    private static void send(List<int[]> events) {
        if (events.isEmpty()) return;
        INPUT[] inputs = (INPUT[]) new INPUT().toArray(events.size());
        for (int i = 0; i < inputs.length; i++) {
            int[] e = events.get(i);
            inputs[i].type = new WinDef.DWORD(INPUT.INPUT_KEYBOARD);
            inputs[i].input.setType("ki");
            inputs[i].input.ki.wVk = new WinDef.WORD(e[0]);
            inputs[i].input.ki.wScan = new WinDef.WORD(e[1]);
            inputs[i].input.ki.dwFlags = new WinDef.DWORD(e[2]);
        }
        WinDef.DWORD sent = User32.INSTANCE.SendInput(new WinDef.DWORD(inputs.length), inputs, inputs[0].size());
        if (sent.intValue() != inputs.length) throw new IllegalStateException("Windows blocked the key press");
    }
}
