package de.challengeplugin.api;

/**
 * Einstiegspunkt einer Java-Erweiterung. Die Klasse steht als "main" in der erweiterung.yml der Jar
 * und braucht einen öffentlichen Konstruktor ohne Parameter.
 */
public interface ChallengeExtension {
    /** Hier alles über den Kontext anmelden. Wirft die Methode, wird die Erweiterung komplett zurückgenommen. */
    void onLoad(ExtensionContext ctx) throws Exception;

    /** Aufräumen, was nicht über den Kontext lief. Challenges, Auslöser usw. entfernt das Plugin selbst. */
    default void onUnload() {}
}
