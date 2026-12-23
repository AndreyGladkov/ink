package io.github.andreygladkov.inkmessages

import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmessages.contacts.Participant
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class LabelsTest {
    private val labels = Labels(ApplicationProvider.getApplicationContext())
    private val konstantin = Participant("+79007009001", "Константин Константинопольский")

    @Test fun aGroupIsNamedByFirstNamesAndOnePersonInFull() {
        assertEquals("Константин Константинопольский", labels.shortTitle(listOf(konstantin)))
        assertEquals("Константин, Мама, 900", labels.shortTitle(listOf(konstantin, Participant("+79001112233", "Мама"), Participant("900"))))
    }

    @Test fun membersOfAGroupWithTheSameFirstNameAreNamedInFull() {
        val people = listOf(Participant("+79001112233", "Анна Иванова"), Participant("+79001112234", "Анна Петрова"), konstantin)
        assertEquals("Анна Иванова, Анна Петрова, Константин", labels.shortTitle(people))
    }
}
