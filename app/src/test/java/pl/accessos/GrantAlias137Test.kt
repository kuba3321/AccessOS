package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class GrantAlias137Test {
    @Test fun repeatedReadsKeepTheWireAliasAndCopiesUseTheirOwnFields() {
        val grant=Grant61("org.tools.reader","s1",1,"Słownik • PL",Access61.NAV)
        val alias=grant.alias
        assertEquals("xc9c7b1ee_Słownik_PL",alias)
        assertSame(alias,grant.alias)
        assertEquals("x0d751f3f_Słownik_PL",grant.copy(signer="s2").alias)
        assertEquals("xf3423ba7_Słownik_PL",grant.copy(version=2).alias)
        assertEquals("x8d6c3f6a_Słownik_PL",grant.copy(pkg="org.tools.other").alias)
        assertEquals("xc9c7b1ee_Mapa_2",grant.copy(label="Mapa 2").alias)
        assertEquals("clock",grant.copy(pkg="com.android.deskclock").alias)
        val read=grant.copy(mode=Access61.READ)
        assertEquals(alias,read.alias)
        assertFalse(grant.permits(read))
        assertSame(alias,grant.alias)
    }
}
