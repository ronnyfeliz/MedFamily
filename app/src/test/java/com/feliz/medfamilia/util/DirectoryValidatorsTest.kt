package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.HealthFacilityContact
import com.feliz.medfamilia.data.model.PharmacyContact
import org.junit.Assert.*
import org.junit.Test

class DirectoryValidatorsTest {
    @Test
    fun `google maps url accepts valid maps links and rejects arbitrary urls`() {
        assertTrue(DirectoryValidators.isAllowedGoogleMapsUrl("https://maps.app.goo.gl/abc123"))
        assertTrue(DirectoryValidators.isAllowedGoogleMapsUrl("https://www.google.com/maps/place/Hospital+X"))
        assertTrue(DirectoryValidators.isAllowedGoogleMapsUrl("https://goo.gl/maps/abc123"))
        assertFalse(DirectoryValidators.isAllowedGoogleMapsUrl("https://example.com/maps/place/Hospital+X"))
        assertFalse(DirectoryValidators.isAllowedGoogleMapsUrl("javascript:alert(1)"))
    }

    @Test
    fun `pharmacy and facility maps link is optional but validated when present`() {
        val p = PharmacyContact(commercialName = "Farmacia Uno", primaryPhone = "8095551234", address = "Calle 1 #2", mapsUrl = "https://evil.com")
        val pErr = DirectoryValidators.validatePharmacy(p)
        assertNotNull(pErr)

        val ok = p.copy(mapsUrl = "https://maps.app.goo.gl/abc123")
        assertNull(DirectoryValidators.validatePharmacy(ok))

        val f = HealthFacilityContact(name = "Clinica", type = "Clínica general", nature = "Privado", address = "Calle 3", primaryPhone = "8095551234", mapsUrl = "https://maps.google.com/?q=18.4,-69.9")
        assertNull(DirectoryValidators.validateFacility(f))
    }
}
