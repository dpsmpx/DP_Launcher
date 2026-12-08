// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class SearchLayoutPolicyTest{
    @Test fun normalPhonesRemainCompact(){
        assertFalse(SearchLayoutPolicy.stack(360,1f))
        assertFalse(SearchLayoutPolicy.stack(400,1.3f))
    }
    @Test fun narrowAndLargeFontsStack(){
        assertTrue(SearchLayoutPolicy.stack(280,1f))
        assertTrue(SearchLayoutPolicy.stack(360,1.5f))
        assertTrue(SearchLayoutPolicy.stack(800,2f))
        assertTrue(SearchLayoutPolicy.stack(0,1f))
        assertTrue(SearchLayoutPolicy.stack(360,Float.NaN))
    }
}
