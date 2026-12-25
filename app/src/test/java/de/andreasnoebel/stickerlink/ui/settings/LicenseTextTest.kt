package de.andreasnoebel.stickerlink.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class LicenseTextTest {

    @Test
    fun onlyLinesOfTheSameParagraphAreJoined() {
        val rule = "-".repeat(59)
        val text = """
            Copyright (c) 2010, Google Inc. All rights reserved.

            Redistribution and use in source and binary forms, with or without
            modification, are permitted provided that the following conditions are
            met:

              * Redistributions of source code must retain the above copyright
                notice, this list of conditions and the following disclaimer.
              * Redistributions in binary form must reproduce the above copyright

              (a) You must give any other recipients of the Work or Derivative Works a
              copy of this license in contract, strict liability, or tort, no matter
              (including negligence) how
              (b) Next

            $rule
            HEADING
            Text below it
        """.trimIndent()
        assertEquals(
            """
            Copyright (c) 2010, Google Inc. All rights reserved.

            Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:

            * Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
            * Redistributions in binary form must reproduce the above copyright

            (a) You must give any other recipients of the Work or Derivative Works a copy of this license in contract, strict liability, or tort, no matter (including negligence) how
            (b) Next

            $rule
            HEADING
            Text below it
            """.trimIndent(),
            text.withoutLineBreaksInParagraphs()
        )
    }
}
