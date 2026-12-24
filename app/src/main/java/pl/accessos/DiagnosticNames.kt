package pl.accessos

// Visible actions are a closed subset of read-only tools. No user-supplied system keys.
internal val diagnosticNames = linkedMapOf(
    "internet" to "Czy działa internet?",
    "ring" to "Dlaczego nie słyszę dzwonka?",
    "supply" to "Zasilanie i ładowanie",
    "media" to "Głośność multimediów",
    "outputs" to "Słuchawki i wyjścia dźwięku",
    "wifi" to "Czy Wi-Fi jest włączone?",
    "network" to "Aktywna sieć",
    "airplane" to "Tryb samolotowy",
    "saver" to "Oszczędzanie energii",
    "bluetooth" to "Czy Bluetooth jest włączony?",
    "microphone" to "Dostęp Mili do mikrofonu",
    "connection" to "Połączenie Mili"
)
