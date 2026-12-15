package finance.access.adapters.web

import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.application.AdministrationQuery
import finance.access.application.PersonAdministrationService
import finance.access.application.ProfileAdministrationService
import finance.access.domain.AdminPerson
import finance.access.domain.AdminProfile
import finance.access.domain.AuditPage
import finance.access.domain.DirectoryView
import finance.access.domain.PersonEntry
import finance.access.domain.PersonInput
import finance.access.domain.ProfileInput
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Page
import finance.shared.web.currentActor
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** As exclusões levam a revisão lida no endereço (`?revision=`), não no corpo, que um proxy pode descartar num `DELETE`. */
@RestController
@RequestMapping("/api/companies/{company}/administration")
@CompanyRoutes(CompanyModule.ADMINISTRATION)
class AdministrationController(
    private val directory: AdministrationQuery,
    private val people: PersonAdministrationService,
    private val profiles: ProfileAdministrationService,
) {
    @GetMapping
    fun view(@PathVariable company: String): DirectoryView = directory.view(currentActor(), CompanyId(company))

    @GetMapping("/history")
    fun history(@PathVariable company: String, @RequestParam(required = false) before: Long?): AuditPage =
        directory.history(currentActor(), CompanyId(company), before)

    @GetMapping("/people")
    fun people(
        @PathVariable company: String,
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) after: String?,
    ): Page<PersonEntry> = directory.people(currentActor(), CompanyId(company), q, after)

    @GetMapping("/people/{id}")
    fun person(@PathVariable company: String, @PathVariable id: UUID): AdminPerson =
        directory.person(currentActor(), CompanyId(company), id)

    @PostMapping("/people")
    fun createPerson(@PathVariable company: String, @RequestBody input: PersonInput): AdminPerson =
        people.createPerson(currentActor(), CompanyId(company), input)

    @PutMapping("/people/{id}")
    fun updatePerson(@PathVariable company: String, @PathVariable id: UUID, @RequestBody input: PersonInput): AdminPerson =
        people.updatePerson(currentActor(), CompanyId(company), id, input)

    @DeleteMapping("/people/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deletePerson(@PathVariable company: String, @PathVariable id: UUID, @RequestParam revision: Int) =
        people.deletePerson(currentActor(), CompanyId(company), id, revision)

    @PostMapping("/profiles")
    fun createProfile(@PathVariable company: String, @RequestBody input: ProfileInput): AdminProfile =
        profiles.createProfile(currentActor(), CompanyId(company), input)

    @PutMapping("/profiles/{id}")
    fun updateProfile(@PathVariable company: String, @PathVariable id: UUID, @RequestBody input: ProfileInput): AdminProfile =
        profiles.updateProfile(currentActor(), CompanyId(company), id, input)

    @DeleteMapping("/profiles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteProfile(@PathVariable company: String, @PathVariable id: UUID, @RequestParam revision: Int) =
        profiles.deleteProfile(currentActor(), CompanyId(company), id, revision)
}
