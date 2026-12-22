package app.applynext.core

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Not a test: `SEED=1 ./gradlew testReleaseUnitTest` downloads the job list that is packed into the app. */
class SeedTest {
    @Test fun downloadSeed() {
        assumeTrue(System.getenv("SEED") != null)
        val seed = File("src/main/assets/seed.json").apply { delete() }
        println("packed ${download(seed, null)} posts")
        File(seed.path + ".fja").delete()
    }
}
