package com.desk.dashboard

import com.desk.dashboard.modules.indents
import com.desk.dashboard.tasks.GoogleTasks
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskIndentTest {
    @Test fun googleSubtasksGoUnderTheirParent() {
        val tasks = Json.parseToJsonElement(
            """[{"id":"b","title":"Pack","position":"2","status":"needsAction"},
                {"id":"b2","title":"Charger","position":"2","parent":"b","status":"needsAction"},
                {"id":"a","title":"Book","position":"1","status":"completed"},
                {"id":"b1","title":"Passport","position":"1","parent":"b","status":"completed"},
                {"id":"x","title":"Left behind","position":"3","parent":"gone","status":"needsAction"}]"""
        ).jsonArray.map { it.jsonObject }
        assertEquals(
            listOf("Book" to 0, "Pack" to 0, "Passport" to 1, "Charger" to 1, "Left behind" to 0),
            GoogleTasks.ordered(tasks).map { it.title to it.depth },
        )
    }

    @Test fun indentsByTheParentsThatShow() {
        assertEquals(listOf(0, 1, 2, 1, 0), indents(listOf(0, 1, 2, 1, 0)) { true })
        // With a finished parent hidden, its subtasks move out rather than hang under the task before.
        assertEquals(listOf(0, 0, 0, 1), indents(listOf(0, 0, 1, 2)) { it != 1 })
    }
}
