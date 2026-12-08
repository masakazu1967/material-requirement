package app.materialrequest

import app.materialrequest.adapter.hr.HrDirectoryClient
import app.materialrequest.adapter.hr.ResilientHrDirectory
import app.materialrequest.config.AppProperties
import app.materialrequest.domain.Employee
import app.materialrequest.domain.EmployeeNotFoundException
import app.materialrequest.domain.UpstreamUnavailableException
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

class HrDirectoryTest {
    private val calls = AtomicInteger()

    private fun client(behavior: (Int) -> Employee) =
        HrDirectoryClient {
            behavior(calls.incrementAndGet())
        }

    private fun employee(id: String) = Employee(id, "名前-$id", "D")

    private fun directory(
        client: HrDirectoryClient,
        ttl: Duration = Duration.ofMinutes(15),
        deadline: Duration = Duration.ofSeconds(10),
    ) = ResilientHrDirectory(
        client,
        AppProperties.Hr(retryBackoffs = listOf(Duration.ofMillis(1), Duration.ofMillis(1)), cacheTtl = ttl, overallDeadline = deadline),
        SimpleMeterRegistry(),
    )

    @Test
    fun `同じ従業員の 2 回目は、使い回しから読み、外を呼ばない`() {
        val hr = directory(client { employee("e1") })
        hr.getEmployee("e1")
        hr.getEmployee("e1")
        assertThat(calls.get()).isEqualTo(1)
    }

    @Test
    fun `失敗しても、再試行 2 回までに成功すれば、読める`() {
        val hr = directory(client { n -> if (n < 3) throw IllegalStateException("失敗") else employee("e1") })
        assertThat(hr.getEmployee("e1").name).isEqualTo("名前-e1")
        assertThat(calls.get()).isEqualTo(3)
    }

    @Test
    fun `再試行を使い切ると、読めない状態になる（合計 3 回）`() {
        val hr = directory(client { throw IllegalStateException("失敗") })
        assertThrows<UpstreamUnavailableException> { hr.getEmployee("e1") }
        assertThat(calls.get()).isEqualTo(3)
    }

    @Test
    fun `従業員がいないときは、再試行せず、いないことを返す`() {
        val hr = directory(client { throw EmployeeNotFoundException("e1") })
        assertThrows<EmployeeNotFoundException> { hr.getEmployee("e1") }
        assertThat(calls.get()).isEqualTo(1)
    }

    @Test
    fun `失敗が続くと遮断し、遮断中は外を呼ばずに読めない状態を返す`() {
        val hr = directory(client { throw IllegalStateException("失敗") })
        repeat(5) { assertThrows<UpstreamUnavailableException> { hr.getEmployee("e$it") } }
        val before = calls.get()
        assertThrows<UpstreamUnavailableException> { hr.getEmployee("e-after") }
        assertThat(calls.get()).isEqualTo(before)
    }

    @Test
    fun `全体の期限を超えると、読めない状態になる`() {
        val hr =
            directory(
                client {
                    Thread.sleep(2000)
                    employee("e1")
                },
                deadline = Duration.ofMillis(200),
            )
        val started = System.nanoTime()
        assertThrows<UpstreamUnavailableException> { hr.getEmployee("e1") }
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(1))
    }

    @Test
    fun `期限が切れた使い回しは、読めなくなっていても使わない`() {
        var down = false
        val hr = directory(client { if (down) throw IllegalStateException("止まっている") else employee("e1") }, ttl = Duration.ofMillis(50))
        hr.getEmployee("e1")
        Thread.sleep(120)
        down = true
        assertThrows<UpstreamUnavailableException> { hr.getEmployee("e1") }
    }

    @Test
    fun `氏名を並行にまとめて読み、人事にいない人は含めない`() {
        val hr = directory(client { throw EmployeeNotFoundException("x") })
        assertThat(hr.getEmployeeNames(listOf("a", "b"))).isEmpty()
        val hr2 = directory(HrDirectoryClient { id -> if (id == "gone") throw EmployeeNotFoundException(id) else employee(id) })
        assertThat(hr2.getEmployeeNames(listOf("a", "b", "gone", "a"))).containsOnlyKeys("a", "b")
        assertThat(hr2.getEmployeeNames(emptyList())).isEmpty()
    }
}
