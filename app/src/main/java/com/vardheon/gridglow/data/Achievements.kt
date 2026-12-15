package com.vardheon.gridglow.data

data class Achievement(val id: String, val title: String, val description: String)

object Achievements {
    val all = listOf(
        Achievement("first_clear", "First Spark", "Clear your first line"),
        Achievement("combo3", "Chain Reaction", "Reach a x3 combo"),
        Achievement("combo6", "Overdrive", "Reach a x6 combo"),
        Achievement("combo10", "Unstoppable", "Reach a x10 combo"),
        Achievement("multi3", "Triple Threat", "Clear 3 lines with one piece"),
        Achievement("multi4", "Supernova", "Clear 4 or more lines with one piece"),
        Achievement("allclear", "Clean Slate", "Empty the whole board"),
        Achievement("score1k", "Warming Up", "Score 1,000 in one game"),
        Achievement("score5k", "Glowing", "Score 5,000 in one game"),
        Achievement("score15k", "Radiant", "Score 15,000 in one game"),
        Achievement("score40k", "Legend of the Grid", "Score 40,000 in one game"),
        Achievement("lines500", "Line Sweeper", "Clear 500 lines in total"),
        Achievement("games25", "Regular", "Play 25 games"),
        Achievement("daily", "Daily Devotion", "Finish a Daily Challenge"),
        Achievement("streak7", "Week Warrior", "Play the Daily Challenge 7 days in a row"),
        Achievement("bomber", "Demolition", "Use 10 bombs"),
        Achievement("blitz3k", "Speed Demon", "Score 3,000 in Blitz"),
    )
    fun byId(id: String) = all.first { it.id == id }
}
