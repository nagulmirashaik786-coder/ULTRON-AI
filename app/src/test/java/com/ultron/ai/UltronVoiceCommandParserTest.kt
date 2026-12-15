package com.ultron.ai

import org.junit.Assert.*
import org.junit.Test

class UltronVoiceCommandParserTest {
    @Test fun parsesEnglishTaskCommands() {
        assertEquals("buy milk", UltronVoiceCommandParser.parse("add task buy milk")?.argument)
        assertEquals(2, UltronVoiceCommandParser.parse("complete task 2")?.taskNumber)
        assertEquals(3, UltronVoiceCommandParser.parse("delete task 3")?.taskNumber)
        assertEquals(ParsedVoiceCommand.Action.LIST_TASKS, UltronVoiceCommandParser.parse("show tasks")?.action)
    }

    @Test fun parsesTeluguAndHindiTransliterations() {
        assertEquals("water plants", UltronVoiceCommandParser.parse("task add cheyyi water plants")?.argument)
        assertEquals(ParsedVoiceCommand.Action.COMPLETE_TASK, UltronVoiceCommandParser.parse("task 1 complete cheyyi")?.action)
        assertEquals(ParsedVoiceCommand.Action.LIST_TASKS, UltronVoiceCommandParser.parse("naa tasks chupinchu")?.action)
        assertEquals(ParsedVoiceCommand.Action.DELETE_TASK, UltronVoiceCommandParser.parse("task hatao 2")?.action)
    }

    @Test fun ignoresUnknownOrBlankCommands() {
        assertNull(UltronVoiceCommandParser.parse(""))
        assertNull(UltronVoiceCommandParser.parse("hello ultron"))
    }

    @Test fun rejectsMissingTaskNumberByLeavingItNull() {
        assertNull(UltronVoiceCommandParser.parse("complete task")?.taskNumber)
    }
}
