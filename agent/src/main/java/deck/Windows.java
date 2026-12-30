package deck;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.platform.win32.WinUser.WNDENUMPROC;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;
import java.util.*;

/** Finds an app's open window and brings it to the front. */
final class Windows {
    private interface User extends StdCallLibrary {
        User INSTANCE = com.sun.jna.Native.load("user32", User.class, W32APIOptions.DEFAULT_OPTIONS);
        boolean EnumWindows(WNDENUMPROC each, Pointer data);
        boolean EnumChildWindows(HWND parent, WNDENUMPROC each, Pointer data);
        boolean IsWindowVisible(HWND window);
        boolean IsIconic(HWND window);
        HWND GetWindow(HWND window, int which);
        int GetWindowLong(HWND window, int index);
        int GetWindowTextLength(HWND window);
        int GetWindowText(HWND window, char[] text, int max);
        int GetWindowThreadProcessId(HWND window, IntByReference process);
        HWND GetForegroundWindow();
        boolean ShowWindow(HWND window, int command);
        boolean SetForegroundWindow(HWND window);
        boolean BringWindowToTop(HWND window);
        boolean AttachThreadInput(int from, int to, boolean attach);
        void SwitchToThisWindow(HWND window, boolean altTab);
        void keybd_event(byte key, byte scan, int flags, Pointer extra);
    }

    private interface Kernel extends StdCallLibrary {
        Kernel INSTANCE = com.sun.jna.Native.load("kernel32", Kernel.class, W32APIOptions.DEFAULT_OPTIONS);
        HANDLE OpenProcess(int access, boolean inherit, int process);
        boolean QueryFullProcessImageName(HANDLE process, int flags, char[] name, IntByReference size);
        int GetApplicationUserModelId(HANDLE process, IntByReference size, char[] id);
        boolean CloseHandle(HANDLE handle);
        int GetCurrentThreadId();
    }

    private interface Dwm extends StdCallLibrary {
        Dwm INSTANCE = com.sun.jna.Native.load("dwmapi", Dwm.class);
        int DwmGetWindowAttribute(HWND window, int attribute, IntByReference value, int size);
    }

    static boolean focus(String appId, String target, Set<String> names) {
        User user = User.INSTANCE;
        List<HWND> found = new ArrayList<>(); // front-most first
        user.EnumWindows((window, data) -> {
            // Our own window is drawn by Edge; tapping an Edge tile must not pick it.
            if (isAppWindow(window) && !isOurs(window) && belongs(window, appId, target, names)) found.add(window);
            return true;
        }, null);
        if (found.isEmpty()) return false;
        // Tapping again while the app is in front moves on to its next window.
        HWND front = user.GetForegroundWindow();
        bringForward(found.get(0).equals(front) ? found.get(found.size() - 1) : found.get(0));
        return true;
    }

    /** Brings the Pochitto window forward if it is already open. */
    static boolean focusOwn() {
        List<HWND> found = new ArrayList<>();
        User.INSTANCE.EnumWindows((window, data) -> {
            if (isAppWindow(window) && isOurs(window)) found.add(window);
            return true;
        }, null);
        if (found.isEmpty()) return false;
        bringForward(found.get(0));
        return true;
    }

    private static boolean isOurs(HWND window) {
        char[] title = new char[64];
        int length = User.INSTANCE.GetWindowText(window, title, title.length);
        return new String(title, 0, Math.max(0, length)).equals("Pochitto");
    }

    private static void bringForward(HWND pick) {
        User user = User.INSTANCE;
        HWND front = user.GetForegroundWindow();
        if (user.IsIconic(pick)) user.ShowWindow(pick, 9); // restore

        // Windows only lets the program that last received input change the front window.
        user.keybd_event((byte) 0xE8, (byte) 0, 0, null); // an unassigned key, harmless everywhere
        user.keybd_event((byte) 0xE8, (byte) 0, 2, null);
        int mine = Kernel.INSTANCE.GetCurrentThreadId();
        int theirs = front == null ? 0 : user.GetWindowThreadProcessId(front, new IntByReference());
        boolean attached = theirs != 0 && theirs != mine && user.AttachThreadInput(mine, theirs, true);
        user.BringWindowToTop(pick);
        boolean done = user.SetForegroundWindow(pick);
        if (attached) user.AttachThreadInput(mine, theirs, false);
        if (!done) user.SwitchToThisWindow(pick, true);
    }

    private static boolean isAppWindow(HWND window) {
        User user = User.INSTANCE;
        if (!user.IsWindowVisible(window) || user.GetWindowTextLength(window) == 0) return false;
        if (user.GetWindow(window, 4) != null) return false;          // owned: a dialog
        if ((user.GetWindowLong(window, -20) & 0x80) != 0) return false; // tool window
        IntByReference cloaked = new IntByReference();                // hidden store app or other desktop
        return Dwm.INSTANCE.DwmGetWindowAttribute(window, 14, cloaked, 4) != 0 || cloaked.getValue() != 2;
    }

    private static boolean belongs(HWND window, String appId, String target, Set<String> names) {
        IntByReference pid = new IntByReference();
        User.INSTANCE.GetWindowThreadProcessId(window, pid);
        if (matches(pid.getValue(), appId, target, names)) return true;
        // Store apps are drawn inside a host window; the app itself owns a child of it.
        boolean[] hit = {false};
        User.INSTANCE.EnumChildWindows(window, (child, data) -> {
            IntByReference other = new IntByReference();
            User.INSTANCE.GetWindowThreadProcessId(child, other);
            if (other.getValue() != pid.getValue() && matches(other.getValue(), appId, target, names)) hit[0] = true;
            return !hit[0];
        }, null);
        return hit[0];
    }

    private static boolean matches(int pid, String appId, String target, Set<String> names) {
        Kernel kernel = Kernel.INSTANCE;
        HANDLE process = kernel.OpenProcess(0x1000, false, pid); // limited query
        if (process == null) return false;
        try {
            char[] text = new char[1024];
            IntByReference size = new IntByReference(text.length);
            if (kernel.GetApplicationUserModelId(process, size, text) == 0
                    && new String(text, 0, Math.max(0, size.getValue() - 1)).equalsIgnoreCase(appId)) return true;
            size.setValue(text.length);
            if (!kernel.QueryFullProcessImageName(process, 0, text, size)) return false;
            String path = new String(text, 0, size.getValue()).toLowerCase();
            return path.equals(target) || names.contains(path.substring(path.lastIndexOf('\\') + 1));
        } finally {
            kernel.CloseHandle(process);
        }
    }
}
