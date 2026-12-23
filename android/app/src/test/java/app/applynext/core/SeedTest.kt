package app.applynext.core

import org.json.JSONArray
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Not a test: `SEED=1 ./gradlew testReleaseUnitTest` downloads the job list that is packed into the app. */
class SeedTest {
    @Test fun downloadSeed() {
        assumeTrue(System.getenv("SEED") != null)
        val seed = File("src/main/assets/seed.json").apply { delete() }
        download(seed, null)
        println("packed ${JSONArray(seed.readText()).length()} posts")
        File(seed.path + ".fja").delete()
    }
}
