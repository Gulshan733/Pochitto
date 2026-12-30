package deck;

import java.util.*;

/** Names such as "ctrl+shift+m" mapped to Windows virtual-key codes. */
final class Keys {
    private static final Map<String, Integer> NAMES = new HashMap<>();
    static {
        String[] pairs = ("ctrl:17 control:17 shift:16 alt:18 win:91 enter:13 esc:27 escape:27 tab:9 space:32 backspace:8 "
                + "delete:46 del:46 insert:45 home:36 end:35 pageup:33 pagedown:34 left:37 up:38 right:39 down:40 "
                + "printscreen:44 capslock:20 ;:186 =:187 plus:187 ,:188 -:189 minus:189 .:190 /:191 `:192 [:219 \\:220 ]:221 ':222").split(" ");
        for (String p : pairs) {
            int colon = p.lastIndexOf(':');
            NAMES.put(p.substring(0, colon), Integer.parseInt(p.substring(colon + 1)));
        }
        for (char c = 'a'; c <= 'z'; c++) NAMES.put(String.valueOf(c), (int) Character.toUpperCase(c));
        for (char c = '0'; c <= '9'; c++) NAMES.put(String.valueOf(c), (int) c);
        for (int i = 1; i <= 24; i++) NAMES.put("f" + i, 111 + i);
    }

    static List<Integer> parse(String combo) {
        List<Integer> out = new ArrayList<>();
        for (String part : combo.toLowerCase(Locale.ROOT).split("\\+")) {
            Integer code = NAMES.get(part.trim());
            if (code == null) throw new IllegalArgumentException("Unknown key: " + part.trim());
            out.add(code);
        }
        if (out.isEmpty()) throw new IllegalArgumentException("Empty shortcut");
        return out;
    }

    static int media(String name) {
        return switch (name) {
            case "playpause" -> 0xB3;
            case "next" -> 0xB0;
            case "previous" -> 0xB1;
            case "stop" -> 0xB2;
            case "mute" -> 0xAD;
            case "volumedown" -> 0xAE;
            case "volumeup" -> 0xAF;
            default -> throw new IllegalArgumentException("Unknown media key: " + name);
        };
    }
}
