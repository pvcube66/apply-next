package app.applynext.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.applynext.AppViewModel
import app.applynext.Job
import app.applynext.Mark

@Composable
fun MyListScreen(vm: AppViewModel, onOpen: (Job, String) -> Unit) {
    val marked = vm.marks.entries.mapNotNull { (id, mark) -> vm.job(id)?.let { it to mark } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "title") { Heading("Your", "Plan", "Stay on track", Modifier.statusBarsPadding().padding(20.dp)) }
        if (marked.isEmpty()) item(key = "empty") {
            Text("Open a job and mark it Interested, Preparing or Applied. It will show up here, even after it closes.",
                color = Dim, modifier = Modifier.padding(horizontal = 24.dp))
        }
        listOf(Mark.PREPARING, Mark.INTERESTED, Mark.APPLIED, Mark.SKIP).forEach { group ->
            val jobs = marked.filter { it.second == group }.map { it.first }.sortedBy { it.daysLeft() ?: 9999L }
            if (jobs.isNotEmpty()) {
                item(key = group.name) { SectionTitle(if (group == Mark.SKIP) "Hidden" else group.label, "${jobs.size}") }
                items(jobs, key = { "${group.name}-${it.id}" }) { job ->
                    JobRow(job, group, Modifier.animateItem().padding(horizontal = 20.dp), "list-${job.id}") { onOpen(job, "list-${job.id}") }
                }
            }
        }
    }
}
