# Changelog

## 0.15.0-beta

- A server can keep the mod out of some worlds by listing them in `disabledWorlds`, as a dimension id (`minecraft:the_nether`) or, on Paper, a world name (`world_nether`). Villagers in those worlds act as in vanilla: right-click opens trading at normal prices, the bell just rings, and nothing you do there counts for errands or costs you standing. The villages and standing there are kept and come back when the world is taken off the list. SebastianMonroe asked for it.
- With Country Roads installed (Fabric and NeoForge), a village takes the name on its signposts, so the signs and your errands use the same one. A name the patron gave still comes first, and `useCountryRoadsNames` turns it off. KaktussyBabussy asked for it.
- Dying or leaving the End while the errand tracker was on screen threw you out of the game with "An objective with the name 'villagersremember' already exists". Fixed (issue #2).

## 0.14.1-beta

- Runs on Minecraft 26.4 too, on Fabric, NeoForge and Paper. NeoForge for 26.4 is still in beta and Paper's 26.4 builds are alphas, so try it on a copy of the world first.
- On Paper, the plugin wrote a ClassCastException to the log every time another plugin opened its own menu, for example the origin picker in Origins Reborn. Nothing else went wrong, it was only log spam. Fixed on every Minecraft version (issue #1).

## 0.14.0-beta

- The mod now speaks German, Spanish, French, Brazilian Portuguese and Russian, besides English and Bulgarian. Each player gets their own game language: dialogs, quests, chat, the sidebar, advancements and the settings screen. Players with Mexican Spanish, Portuguese from Portugal and other close languages get the nearest one. Maur0 (Mauro0805) checked the Spanish and Brazilian Portuguese.
- The Tasks and Trade buttons in the greeting are wider, so a long label with a check mark fits.

## 0.13.3-beta

- Runs on Minecraft 26.2, 26.1.2 and 1.21.11 too, on Fabric, NeoForge and Paper. The file name now says the Minecraft version, for example `villagers-remember-fabric-26.2-0.13.3-beta.jar`. A world upgraded from 1.21.11 to 26.x keeps the villagers' memory.
- On 1.21.11, village waystones get their village's name as well. Waystones 21.11.9 drops the name another mod gives a waystone, so the mod sets it again right after the first activation.
- Admins (and the owner of a single player world) see a line when they join if a newer version is out, with a link to its download page. The server checks GitHub once at start. Each time they join they also get a line with the Discord link for questions and bugs. Both can be turned off in the settings (`updateCheck`, `supportMessage`).

## 0.13.2-beta

- The librarian's "Enchant at level 10 (or 30) or higher" errands can be finished now. They compared the level with what the enchant cost (1 to 3 levels) instead of the level shown on the chosen option, so they never moved.

## 0.13.1-beta

- A Paper version: `villagers-remember-paper-0.13.1-beta.jar` runs as a plugin on Paper 26.3, with the same errands and prices as the mod. Paper has no settings screen, so admins edit `plugins/VillagersRemember/villagersremember.json` and run `/errands reload`.
- Taking stonecutter results with shift-click now counts for errands like Make Stone Bricks. Before, only single clicks counted.

## 0.13.0-beta

First public beta for Minecraft 26.3 on Fabric. The mod runs on the server, and players join with a vanilla client.

- Every villager with a job asks for help, and the village bell shows all of the village's errands. There are 21 kinds of tasks, like baking bread or finding a shipwreck.
- Villagers remember you. Your standing grows with each villager and each village, and prices follow it: up to 40% off for friends, up to 50% more if you hurt the village.
- In a new village one villager talks to you first. More open up as you help them, trade with them or raise the village's standing.
- Errands pay experience and standing. Server owners can turn emerald rewards on with `/errands emeralds on`. Items come once, from trials of trust and from each profession's top reward.
- Villages that trust you set emeralds aside in a treasury, and you collect them in your ender chest.
- For the long run there are weekly contracts, legendary items, monthly village orders for the whole server, fame titles and one patron per village.
- The mod has its own advancement tab and a chronicle book. Clients with the mod get a settings screen, where admins can chnage the server's settings.
- Works with Waystones (BlayTheNinth's mod or KawaMood's datapack): village waystones take the name of their village.
- English and Bulgarian.
- On Fabric and on NeoForge 26.3, as two seperate files with the same features.
