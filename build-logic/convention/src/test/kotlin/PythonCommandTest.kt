import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PythonCommandTest {
    private fun versions(vararg answers: Pair<List<String>, String?>): (List<String>) -> String? = answers.toMap()::get

    @Test
    fun `picks python3 when it reports Python 3`() {
        val found = findPython3(versions(listOf("python3") to "Python 3.12.3\n"))

        assertThat(found).isEqualTo(PythonCommand(listOf("python3"), "Python 3.12.3"))
    }

    @Test
    fun `skips a python3 that is missing or prints no version, as the Windows Store stub does`() {
        val found =
            findPython3(
                versions(
                    listOf("python3") to "",
                    listOf("python") to null,
                    listOf("py", "-3") to "Python 3.13.1",
                ),
            )

        assertThat(found?.command).containsExactly("py", "-3").inOrder()
    }

    @Test
    fun `skips Python 2`() {
        val found = findPython3(versions(listOf("python3") to null, listOf("python") to "Python 2.7.18"))

        assertThat(found).isNull()
    }

    @Test
    fun `an explicit command comes first and is used alone`() {
        val found =
            findPython3(
                versions(listOf("/opt/py/bin/python3") to "Python 3.11.9", listOf("python3") to "Python 3.12.3"),
                explicit = "/opt/py/bin/python3",
            )

        assertThat(found?.command).containsExactly("/opt/py/bin/python3")
    }

    @Test
    fun `an explicit command that is not Python 3 is not replaced by another`() {
        val found = findPython3(versions(listOf("python3") to "Python 3.12.3"), explicit = "/missing/python")

        assertThat(found).isNull()
    }
}
