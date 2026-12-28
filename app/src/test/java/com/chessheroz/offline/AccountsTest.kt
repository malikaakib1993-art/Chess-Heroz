package com.chessheroz.offline

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class AccountsTest {
    private val file = """{"project_info":{"project_id":"demo-obsidian"},"client":[
        {"client_info":{"android_client_info":{"package_name":"com.other"}},"api_key":[{"current_key":"WRONG"}]},
        {"client_info":{"android_client_info":{"package_name":"com.obsidiangambit.chess"}},"oauth_client":[{"client_id":"android.id","client_type":1},{"client_id":"web.id","client_type":3}],"api_key":[{"current_key":"KEY"}]}]}"""

    @Test fun readsTheFileOfFirebase() {
        val config = AccountConfig.parse(file, "com.obsidiangambit.chess")!!
        assertEquals("demo-obsidian", config.project); assertEquals("KEY", config.apiKey); assertEquals("web.id", config.googleClient)
        assertFalse(config.testing); assertTrue(config.identity.startsWith("https://"))
        assertNull(AccountConfig.parse(file, "com.somebody")); assertNull(AccountConfig.parse("{}", "x")); assertNull(AccountConfig.parse("no json", "x"))
    }

    @Test fun theFileInTheGameIsComplete() {
        // Gradle runs unit tests in the folder of the module.
        val real = java.io.File("src/main/assets/google-services.json"); assumeTrue(real.exists())
        val config = AccountConfig.parse(real.readText(), "com.obsidiangambit.chess")!!
        assertTrue("Google sign-in needs the web client", config.googleClient.endsWith(".apps.googleusercontent.com"))
        assertTrue(config.apiKey.isNotEmpty() && config.project.isNotEmpty()); assertFalse("no test server in the real game", config.testing)
    }

    private val phone = Progress("AAKIB", Record(1540, 2, 5, 1, 2), 300, setOf("RUY LOPEZ", "ITALIAN GAME"), setOf(0, 8), mapOf("LYRA1" to 4), 2_000L, setOf(20815), setOf(20808), 11, "abcd+/=")
    private val cloud = Progress("AAKIB", Record(1610, 0, 9, 2, 6), 120, setOf("RUY LOPEZ", "SICILIAN DEFENCE"), setOf(0, 4), mapOf("LYRA1" to 2, "LYRA2" to 1), 1_000L)

    @Test fun progressSurvivesTheJourney() {
        assertEquals(phone, Progress.parse(phone.json(), 2_000L))
        assertEquals("damaged data is an empty progress, not a crash", Progress(saved = 5L), Progress.parse("{", 5L))
        assertEquals(Record(), Progress.parse("""{"record":"9999999,1,1,1,1","crowns":-5}""", 0L).record)
    }

    @Test fun guestAndAccountAreJoinedWithoutLosingAnything() {
        val both = phone.join(cloud, same = false)
        assertEquals(1610, both.record.rating); assertEquals(300, both.crowns)
        assertEquals(setOf("RUY LOPEZ", "ITALIAN GAME", "SICILIAN DEFENCE"), both.openings); assertEquals(setOf(0, 4, 8), both.boards)
        assertEquals(mapOf("LYRA1" to 4, "LYRA2" to 1), both.beaten)
        assertEquals("joining twice changes nothing more", both, both.join(both, same = true))
    }

    @Test fun theChosenPictureStays() {
        val bare = cloud.copy(saved = 9_000L); val other = cloud.copy(avatar = 3, saved = 1L)
        assertEquals("a guest brings the picture along", 11, phone.join(bare, same = false).avatar); assertEquals("abcd+/=", phone.join(bare, same = false).photo)
        assertEquals("the account has one already", 3, phone.join(other, same = false).avatar); assertEquals("", phone.join(other, same = false).photo)
        assertEquals("a removed photo does not come back", "", phone.copy(photo = "", saved = 3_000L).join(phone, same = true).photo)
        assertEquals("damaged pictures are dropped", Progress(), Progress.parse("""{"avatar":99,"photo":"<x>"}""", 0L))
    }

    @Test fun playersHaveALastingId() {
        val ids = (1..5_000).map { PlayerCard.id("player$it") }
        assertEquals(ids.size, ids.toSet().size); assertTrue(ids.all { it.matches(Regex("OG-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}")) })
        assertEquals(PlayerCard.id("a"), PlayerCard.id("a")); assertEquals(PlayerCard.AVATARS, PlayerCard.names.size)
    }

    @Test fun spentCrownsDoNotComeBack() {
        assertEquals(20, phone.copy(crowns = 20, saved = 3_000L).join(cloud, same = true).crowns)
        assertEquals("the other phone played later", 120, phone.copy(saved = 500L).join(cloud, same = true).crowns)
    }

    /** Against the test server of Firebase; runs in the "Accounts" workflow, which names its address. */
    @Test fun aPlayerSignsInSavesChangesPhonesAndDeletes() {
        val address = System.getenv("FIREBASE_TEST"); assumeTrue(address != null)
        val server = AccountServer(AccountConfig("demo-obsidian", "KEY", "web.id", address!!))
        fun person(id: String, mail: String) = """{"sub":"$id","email":"$mail","name":"Test Player","email_verified":true}"""
        val number = System.nanoTime()
        val mine = person("a$number", "a$number@example.com")

        val first = server.signIn(Provider.GOOGLE, mine)
        assertTrue(first.uid.isNotEmpty()); assertEquals("Google", first.provider)
        assertEquals("a new account takes the guest's progress", phone, server.sync(first, phone, false))

        // A new phone knows nothing and gets everything back.
        val second = server.signIn(Provider.GOOGLE, mine)
        assertEquals(first.uid, second.uid)
        val restored = server.sync(second, Progress(), false)
        assertEquals(phone.copy(saved = restored.saved), restored)

        // Somebody else sees nothing of it, and may not read or change it.
        val other = server.signIn(Provider.FACEBOOK, person("b$number", "b$number@example.com"))
        assertNotEquals(first.uid, other.uid)
        assertEquals(Progress(saved = 1L), server.sync(other, Progress(saved = 1L), false))
        val thief = Session(first.uid, other.refresh, "Facebook", "")
        try { server.sync(thief, Progress(crowns = 9, saved = Long.MAX_VALUE), true); fail("foreign progress was open") } catch (e: AccountException) { assertEquals("PERMISSION_DENIED", e.code) }

        server.delete(first)
        try { server.sync(second, Progress(), true); fail("the account still works") } catch (e: AccountException) { println("after deleting: ${e.code}") }
        val again = server.signIn(Provider.GOOGLE, mine)
        assertEquals("nothing is left after deleting", Progress(saved = 1L), server.sync(again, Progress(saved = 1L), false))
    }
}
