package com.kurtulusocl.bookreader.speech

import com.kurtulusocl.bookreader.data.SearchHit
import com.kurtulusocl.bookreader.text.Chapter
import kotlinx.coroutines.flow.StateFlow

/**
 * Reads a book aloud. One instance lives as long as the app, so reading goes on when the screen is
 * left or switched off. All calls must be made on the main thread.
 */
interface PlaybackController {

    val state: StateFlow<PlaybackState>

    /** Loads the book at the place where the user stopped. Does nothing if it is already loaded. */
    fun open(bookId: String)

    /** Starts or resumes reading; false if it cannot start (see [PlaybackState.messageRes]). */
    fun play(): Boolean

    fun pause()

    /** Pauses and ends the listening session (the notification goes away). The place is kept. */
    fun stop()

    /** Moves to the next sentence; after the last one, to the first sentence of the next page. */
    fun nextSentence()

    /** Moves to the previous sentence; before the first one, to the last sentence of the previous page. */
    fun previousSentence()

    fun nextPage()

    fun previousPage()

    /** Goes to the start of the zero-based [pageIndex]; ignored if there is no such page. Reading goes on there if it was playing. */
    fun goToPage(pageIndex: Int)

    /** Goes to the sentence of [pageIndex] that contains the character [charOffset]. */
    fun goToPosition(pageIndex: Int, charOffset: Int)

    /**
     * Goes to the sentence of [pageIndex] that contains the character [charOffset] and reads on from it, also when
     * reading was paused. False if reading cannot start (see [PlaybackState.messageRes]).
     */
    fun playFrom(pageIndex: Int, charOffset: Int): Boolean

    /** Pauses the reading after [minutes]; null cancels the timer. There is no timer unless the user sets one. */
    fun setSleepTimer(minutes: Int?)

    /** The table of contents of the open book; empty if there is none. */
    suspend fun chapters(): List<Chapter>

    /**
     * Searches the whole open book for [query].
     *
     * @param onProgress called after every page with the number of pages searched and the total.
     */
    suspend fun search(query: String, onProgress: (done: Int, total: Int) -> Unit): List<SearchHit>

    /** 1.0 is the normal speed. */
    fun setSpeechRate(rate: Float)

    fun setLanguage(languageTag: String)

    /** Picks a voice for the current language; null means automatic. */
    fun setVoice(voiceName: String?)

    /** Releases the book if it is the one loaded, for example because it is being deleted. */
    fun closeBook(bookId: String)
}
