package com.example.data

import com.example.model.GameSummary
import com.example.model.normalizeGameId

object CuratedCatalog {
    val featuredGames: List<GameSummary> = listOf(
        GameSummary(
            id = normalizeGameId("Elden Ring"),
            title = "Elden Ring",
            releaseDate = "Feb 25, 2022",
            releaseYear = "2022",
            developer = "FromSoftware",
            primaryGenre = "Action RPG",
            genres = listOf("Action RPG", "Open World", "Souls-like"),
            platforms = listOf("PS5", "PS4", "Xbox", "PC"),
            criticScore = 96,
            userScore = 8.9,
            shortSummary = "Vast open-world fantasy RPG blending punishing combat with unprecedented exploration freedom."
        ),
        GameSummary(
            id = normalizeGameId("Baldur's Gate 3"),
            title = "Baldur's Gate 3",
            releaseDate = "Aug 3, 2023",
            releaseYear = "2023",
            developer = "Larian Studios",
            primaryGenre = "RPG",
            genres = listOf("RPG", "Turn-Based", "Fantasy"),
            platforms = listOf("PC", "PS5", "Xbox"),
            criticScore = 96,
            userScore = 9.2,
            shortSummary = "A monumental Dungeons & Dragons epic defined by player choice, reactivity, and memorable companions."
        ),
        GameSummary(
            id = normalizeGameId("The Legend of Zelda: Tears of the Kingdom"),
            title = "The Legend of Zelda: Tears of the Kingdom",
            releaseDate = "May 12, 2023",
            releaseYear = "2023",
            developer = "Nintendo EPD",
            primaryGenre = "Adventure",
            genres = listOf("Action-Adventure", "Open World", "Puzzle"),
            platforms = listOf("Switch"),
            criticScore = 96,
            userScore = 9.0,
            shortSummary = "Physics-driven sandbox adventure spanning Hyrule's skies, surface, and subterranean depths."
        ),
        GameSummary(
            id = normalizeGameId("Hades"),
            title = "Hades",
            releaseDate = "Sep 17, 2020",
            releaseYear = "2020",
            developer = "Supergiant Games",
            primaryGenre = "Roguelike",
            genres = listOf("Roguelike", "Action", "Indie"),
            platforms = listOf("PC", "Switch", "PS5", "Xbox"),
            criticScore = 93,
            userScore = 9.1,
            shortSummary = "Crisp hack-and-slash dungeon crawler weaving Greek myth and heartfelt character storytelling."
        ),
        GameSummary(
            id = normalizeGameId("Cyberpunk 2077"),
            title = "Cyberpunk 2077",
            releaseDate = "Dec 10, 2020",
            releaseYear = "2020",
            developer = "CD Projekt Red",
            primaryGenre = "Sci-Fi RPG",
            genres = listOf("Action RPG", "Sci-Fi", "Open World"),
            platforms = listOf("PC", "PS5", "Xbox"),
            criticScore = 86,
            userScore = 8.4,
            shortSummary = "High-style dystopian RPG set across Night City, revitalized by Update 2.0 and Phantom Liberty."
        ),
        GameSummary(
            id = normalizeGameId("Red Dead Redemption 2"),
            title = "Red Dead Redemption 2",
            releaseDate = "Oct 26, 2018",
            releaseYear = "2018",
            developer = "Rockstar Games",
            primaryGenre = "Open World",
            genres = listOf("Action-Adventure", "Western", "Open World"),
            platforms = listOf("PS4", "Xbox", "PC"),
            criticScore = 97,
            userScore = 8.8,
            shortSummary = "An intimate, painstakingly realized Western tragedy following Arthur Morgan at the frontier's close."
        ),
        GameSummary(
            id = normalizeGameId("Hollow Knight"),
            title = "Hollow Knight",
            releaseDate = "Feb 24, 2017",
            releaseYear = "2017",
            developer = "Team Cherry",
            primaryGenre = "Metroidvania",
            genres = listOf("Metroidvania", "Indie", "Platformer"),
            platforms = listOf("PC", "Switch", "PS4", "Xbox"),
            criticScore = 90,
            userScore = 9.2,
            shortSummary = "Hand-drawn subterranean action adventure celebrated for tight combat and haunting atmosphere."
        ),
        GameSummary(
            id = normalizeGameId("Disco Elysium"),
            title = "Disco Elysium",
            releaseDate = "Oct 15, 2019",
            releaseYear = "2019",
            developer = "ZA/UM",
            primaryGenre = "Narrative RPG",
            genres = listOf("RPG", "Mystery", "Indie"),
            platforms = listOf("PC", "Switch", "PS5", "Xbox"),
            criticScore = 97,
            userScore = 8.9,
            shortSummary = "A razor-sharp, richly written detective RPG where your own fractured psyche argues back."
        ),
        GameSummary(
            id = normalizeGameId("God of War Ragnarök"),
            title = "God of War Ragnarök",
            releaseDate = "Nov 9, 2022",
            releaseYear = "2022",
            developer = "Santa Monica Studio",
            primaryGenre = "Action",
            genres = listOf("Action-Adventure", "Mythology", "Story"),
            platforms = listOf("PS5", "PS4", "PC"),
            criticScore = 94,
            userScore = 8.7,
            shortSummary = "Visceral Norse action drama balancing titanic set pieces with a father-son reckoning."
        ),
        GameSummary(
            id = normalizeGameId("Astro Bot"),
            title = "Astro Bot",
            releaseDate = "Sep 6, 2024",
            releaseYear = "2024",
            developer = "Team Asobi",
            primaryGenre = "Platformer",
            genres = listOf("Platformer", "Family", "3D"),
            platforms = listOf("PS5"),
            criticScore = 94,
            userScore = 9.1,
            shortSummary = "Inventive, joyful 3D platformer bursting with DualSense craft and PlayStation heritage."
        )
    )

    val mobileGames: List<GameSummary> = listOf(
        GameSummary(
            id = normalizeGameId("Genshin Impact"),
            title = "Genshin Impact",
            releaseDate = "Sep 28, 2020",
            releaseYear = "2020",
            developer = "HoYoverse",
            primaryGenre = "Action RPG",
            genres = listOf("Action RPG", "Open World", "Gacha"),
            platforms = listOf("iOS", "Android", "PC", "PS5"),
            criticScore = 84,
            userScore = 8.2,
            shortSummary = "Expansive elemental open-world RPG with cross-progression across mobile, PC, and console."
        ),
        GameSummary(
            id = normalizeGameId("PUBG Mobile"),
            title = "PUBG Mobile",
            releaseDate = "Mar 19, 2018",
            releaseYear = "2018",
            developer = "LightSpeed Studios",
            primaryGenre = "Battle Royale",
            genres = listOf("Battle Royale", "Shooter", "Multiplayer"),
            platforms = listOf("iOS", "Android"),
            criticScore = 82,
            userScore = 8.0,
            shortSummary = "Tactical 100-player battle royale built for touchscreens with deep sensitivity and gyro tuning."
        ),
        GameSummary(
            id = normalizeGameId("Call of Duty: Mobile"),
            title = "Call of Duty: Mobile",
            releaseDate = "Oct 1, 2019",
            releaseYear = "2019",
            developer = "TiMi Studio Group",
            primaryGenre = "FPS",
            genres = listOf("Shooter", "Multiplayer", "Battle Royale"),
            platforms = listOf("iOS", "Android"),
            criticScore = 81,
            userScore = 8.3,
            shortSummary = "Fast-paced ranked multiplayer and battle royale uniting classic Call of Duty maps and loadouts."
        ),
        GameSummary(
            id = normalizeGameId("Brawl Stars"),
            title = "Brawl Stars",
            releaseDate = "Dec 12, 2018",
            releaseYear = "2018",
            developer = "Supercell",
            primaryGenre = "Action",
            genres = listOf("Action", "MOBA", "Multiplayer"),
            platforms = listOf("iOS", "Android"),
            criticScore = 79,
            userScore = 8.5,
            shortSummary = "Snappy 3v3 hero brawler packed with rotating modes, gadgets, and competitive ranked play."
        ),
        GameSummary(
            id = normalizeGameId("Clash Royale"),
            title = "Clash Royale",
            releaseDate = "Mar 2, 2016",
            releaseYear = "2016",
            developer = "Supercell",
            primaryGenre = "Strategy",
            genres = listOf("Strategy", "Card Battler", "Multiplayer"),
            platforms = listOf("iOS", "Android"),
            criticScore = 86,
            userScore = 8.1,
            shortSummary = "Real-time head-to-head lane battler fusing deck building, elixir timing, and tower defense."
        ),
        GameSummary(
            id = normalizeGameId("Honkai: Star Rail"),
            title = "Honkai: Star Rail",
            releaseDate = "Apr 26, 2023",
            releaseYear = "2023",
            developer = "HoYoverse",
            primaryGenre = "Turn-Based RPG",
            genres = listOf("RPG", "Turn-Based", "Sci-Fi"),
            platforms = listOf("iOS", "Android", "PC", "PS5"),
            criticScore = 85,
            userScore = 8.6,
            shortSummary = "Polished space-fantasy turn-based RPG praised for snappy combat, writing, and mobile polish."
        ),
        GameSummary(
            id = normalizeGameId("Mobile Legends: Bang Bang"),
            title = "Mobile Legends: Bang Bang",
            releaseDate = "Jul 14, 2016",
            releaseYear = "2016",
            developer = "Moonton",
            primaryGenre = "MOBA",
            genres = listOf("MOBA", "Strategy", "Multiplayer"),
            platforms = listOf("iOS", "Android"),
            criticScore = 78,
            userScore = 8.0,
            shortSummary = "Global 5v5 mobile MOBA phenomenon built around brisk 15-minute matches and deep hero roles."
        ),
        GameSummary(
            id = normalizeGameId("Marvel Snap"),
            title = "Marvel Snap",
            releaseDate = "Oct 18, 2022",
            releaseYear = "2022",
            developer = "Second Dinner",
            primaryGenre = "Card Game",
            genres = listOf("Card Battler", "Strategy", "Indie"),
            platforms = listOf("iOS", "Android", "PC"),
            criticScore = 85,
            userScore = 8.4,
            shortSummary = "Blazing-fast 3-minute competitive card battler built around clever bluffing and location twists."
        ),
        GameSummary(
            id = normalizeGameId("League of Legends: Wild Rift"),
            title = "League of Legends: Wild Rift",
            releaseDate = "Oct 27, 2020",
            releaseYear = "2020",
            developer = "Riot Games",
            primaryGenre = "MOBA",
            genres = listOf("MOBA", "Competitive", "Strategy"),
            platforms = listOf("iOS", "Android"),
            criticScore = 83,
            userScore = 8.2,
            shortSummary = "Riot's twin-stick console and mobile adaptation of League of Legends with crisp 60–120 FPS action."
        ),
        GameSummary(
            id = normalizeGameId("Clash of Clans"),
            title = "Clash of Clans",
            releaseDate = "Aug 2, 2012",
            releaseYear = "2012",
            developer = "Supercell",
            primaryGenre = "Strategy",
            genres = listOf("Strategy", "Base Builder", "Multiplayer"),
            platforms = listOf("iOS", "Android"),
            criticScore = 80,
            userScore = 8.3,
            shortSummary = "Evergreen base-building strategy classic anchored by Clan Wars and long-term village mastery."
        )
    )

    val suggestedQueries: List<String> = listOf(
        "Elden Ring",
        "Baldur's Gate 3",
        "Genshin Impact",
        "PUBG Mobile",
        "Brawl Stars",
        "Call of Duty: Mobile",
        "Clash Royale",
        "Hades II",
        "The Witcher 3",
        "Honkai: Star Rail",
        "Persona 5 Royal",
        "Alan Wake 2"
    )

    val suggestedMobileQueries: List<String> = listOf(
        "PUBG Mobile",
        "Genshin Impact",
        "Brawl Stars",
        "Call of Duty: Mobile",
        "Clash Royale",
        "Honkai: Star Rail",
        "Mobile Legends: Bang Bang",
        "League of Legends: Wild Rift",
        "Marvel Snap",
        "Clash of Clans",
        "Free Fire",
        "Brotato"
    )

    val quickGenres: List<String> = listOf(
        "Mobile",
        "Action RPG",
        "Sci-Fi",
        "Indie",
        "Strategy",
        "Horror",
        "Roguelike",
        "Platformer",
        "Upcoming"
    )
}
