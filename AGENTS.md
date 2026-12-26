# Kiwami UI migration

The goal is to migrate the entire app to Jetpack Compose. Use Compose for new UI and finish each migrated screen in Compose, including controls, dialogs, previews and animations. A ComposeView can host a screen in an existing Fragment. Avoid embedding legacy controls through AndroidView in migrated content.

Preserve the existing typography, descriptions, interactions, motion, light and dark themes, OLED backgrounds and saved preference keys. Reuse data, caching and navigation logic.

Prioritize smooth scrolling, tab changes and opening media details on budget phones. Aim for a steady 60 fps on 60 Hz displays and match higher refresh rates where possible. Keep expensive work off the main thread and pause decorative motion when hidden. Verify performance with comparable frame timing measurements before claiming improvements.
