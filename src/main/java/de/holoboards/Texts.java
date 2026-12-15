package de.holoboards;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.util.Map;

/** MiniMessage helper. Also understands legacy codes like &c, &l and &#ff8800. */
final class Texts {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Map<Character, String> LEGACY = Map.ofEntries(
            Map.entry('0', "<black>"), Map.entry('1', "<dark_blue>"), Map.entry('2', "<dark_green>"),
            Map.entry('3', "<dark_aqua>"), Map.entry('4', "<dark_red>"), Map.entry('5', "<dark_purple>"),
            Map.entry('6', "<gold>"), Map.entry('7', "<gray>"), Map.entry('8', "<dark_gray>"),
            Map.entry('9', "<blue>"), Map.entry('a', "<green>"), Map.entry('b', "<aqua>"),
            Map.entry('c', "<red>"), Map.entry('d', "<light_purple>"), Map.entry('e', "<yellow>"),
            Map.entry('f', "<white>"), Map.entry('k', "<obfuscated>"), Map.entry('l', "<bold>"),
            Map.entry('m', "<strikethrough>"), Map.entry('n', "<underlined>"), Map.entry('o', "<italic>"),
            Map.entry('r', "<reset>"));

    private Texts() {}

    static String legacyToMini(String in) {
        String s = in.replaceAll("&#([0-9a-fA-F]{6})", "<#$1>");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length() && LEGACY.containsKey(Character.toLowerCase(s.charAt(i + 1)))) {
                sb.append(LEGACY.get(Character.toLowerCase(s.charAt(i + 1))));
                i++;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static Component parse(String text, TagResolver... resolvers) {
        return MM.deserialize(legacyToMini(text == null ? "" : text), resolvers);
    }

    /** Turns off Minecraft's default italics for item names and lore, unless italic was set explicitly. */
    static Component noItalic(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static String stripTags(String text) {
        return MM.stripTags(legacyToMini(text == null ? "" : text));
    }
}
