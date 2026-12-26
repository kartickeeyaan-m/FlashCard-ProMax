package com.github.jvsena42.loopky.presentation.study

import com.github.jvsena42.loopky.data.repository.CardRepository
import com.github.jvsena42.loopky.data.repository.DeckRepository
import com.github.jvsena42.loopky.data.repository.SrsRepository
import com.github.jvsena42.loopky.domain.model.Card
import com.github.jvsena42.loopky.domain.model.Deck
import com.github.jvsena42.loopky.domain.model.SrsGrade

/** The user's existing decks, never a new deck or duplicated vocabulary. */
data class TagStudyGroup(
    val decks: List<Deck>,
    val cards: List<Card>,
    val ratings: Map<Pair<String, String>, SrsGrade>,
) {
    val gradeCounts: Map<SrsGrade, Int> get() = ratings.values.groupingBy { it }.eachCount()
    fun queue(grade: SrsGrade? = null, shuffle: Boolean = false): List<Card> {
        val selected = cards.filter { grade == null || ratings[it.deckId to it.id] == grade }
        return if (shuffle) selected.shuffled() else selected
    }
}

fun matchingPrivateDecks(decks: List<Deck>, tag: String): List<Deck> =
    decks.filter { deck -> deck.tags.any { it.value.trim().equals(tag.trim(), ignoreCase = true) } }
        .distinctBy { it.id }
        .sortedWith(compareBy({ it.title.lowercase() }, { it.id }))

suspend fun loadTagStudyGroup(
    tag: String,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    srsRepository: SrsRepository,
): TagStudyGroup {
    val decks = matchingPrivateDecks(deckRepository.listOwned(), tag)
    val cards = decks.flatMap { cardRepository.fetchByDeck(it).getOrThrow() }
        .distinctBy { it.deckId to it.id }
    srsRepository.loadStates(decks)
    val ratings = mutableMapOf<Pair<String, String>, SrsGrade>()
    for (deck in decks) {
        check(srsRepository.isStateLoaded(deck.id)) { "Could not load progress for ${deck.title}" }
        val states = srsRepository.statesForDeck(deck.id)
        for (card in cards.filter { it.deckId == deck.id }) {
            states[card.id]?.lastGrade?.let { ratings[deck.id to card.id] = it }
        }
    }
    return TagStudyGroup(decks, cards, ratings)
}

/** Reset only the decks shown in the confirmed group; report any individual write failures. */
suspend fun resetTagGroup(group: TagStudyGroup, srs: SrsRepository): List<String> =
    group.decks.mapNotNull { deck -> if (srs.resetProgress(deck.id).isFailure) deck.id else null }
