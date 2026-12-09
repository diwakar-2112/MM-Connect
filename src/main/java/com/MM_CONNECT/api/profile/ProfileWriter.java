package com.MM_CONNECT.api.profile;

import com.MM_CONNECT.api.matching.MatchProfile;
import com.MM_CONNECT.api.matching.MatchProfileRepository;
import com.MM_CONNECT.api.profile.dto.EducationLevel;
import com.MM_CONNECT.api.profile.dto.OnboardingRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.UUID;

/** Writes the canonical profile, preferences and matching copy as one transaction. */
@Service
public class ProfileWriter {
    private final ProfileRepository profileRepository;
    private final PartnerPreferenceRepository preferenceRepository;
    private final MatchProfileRepository matchProfileRepository;

    public ProfileWriter(ProfileRepository profiles, PartnerPreferenceRepository preferences,
                         MatchProfileRepository matches) {
        profileRepository = profiles;
        preferenceRepository = preferences;
        matchProfileRepository = matches;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void write(UUID authenticatedUserId, OnboardingRequest request, boolean published) {
        // The caller holds the account lock and decides whether the canonical data is published.
        Profile profile = profileRepository.findById(authenticatedUserId).orElseGet(Profile::new);
        profile.setUserId(authenticatedUserId);

        // 2. Update Profile fields
        profile.setProfileCreatedFor(request.profileCreatedFor());
        profile.setFullName(request.basicDetails().fullName());
        profile.setGender(request.basicDetails().gender());
        profile.setDateOfBirth(request.basicDetails().dateOfBirth());
        profile.setHeightCm(request.basicDetails().heightCm());
        profile.setMaritalStatus(request.basicDetails().maritalStatus());

        profile.setReligion(request.background().religion());
        profile.setCommunity(request.background().community());
        profile.setShowCommunity(request.background().showCommunityOnProfile());

        writeEducationAndCareer(profile, request.educationAndCareer());

        profile.setCurrentCity(request.locationAndFamily().currentCity());
        profile.setNativePlace(request.locationAndFamily().nativePlace());
        profile.setFamilyType(request.locationAndFamily().familyType());
        profile.setFatherOccupation(request.locationAndFamily().fatherOccupation());

        profile.setFoodPreference(request.lifestyle().foodPreference());
        profile.setSmoking(request.lifestyle().smoking());
        profile.setAlcohol(request.lifestyle().alcohol());
        profile.setInterests(request.lifestyle().interests());
        applyAdditionalProfileFields(profile, request);
        profile.setUpdatedAt(Instant.now());

        profileRepository.save(profile);

        // 3. Update Partner Preferences
        PartnerPreference prefs = preferenceRepository.findById(authenticatedUserId)
                .orElseGet(PartnerPreference::new);
        prefs.setUserId(authenticatedUserId);
        prefs.setPrefAgeMin(request.partnerPreferences().minAge());
        prefs.setPrefAgeMax(request.partnerPreferences().maxAge());
        prefs.setPrefLocations(request.partnerPreferences().preferredLocations());
        prefs.setPrefEducation(request.partnerPreferences().preferredEducation());
        applyAdditionalPreferenceFields(prefs, request.partnerPreferences());
        prefs.setUpdatedAt(Instant.now());

        preferenceRepository.save(prefs);

        // 4. Sync changes to MatchProfile table so Discovery stays accurate!
        int updatedAge = Period.between(request.basicDetails().dateOfBirth(), LocalDate.now()).getYears();

        MatchProfile matchData = matchProfileRepository.findById(authenticatedUserId)
                .orElseGet(MatchProfile::new);
        matchData.setUserId(authenticatedUserId);
        matchData.setGender(request.basicDetails().gender());
        matchData.setBirthDate(request.basicDetails().dateOfBirth());
        matchData.setAge(updatedAge);
        matchData.setMaritalStatus(request.basicDetails().maritalStatus());
        matchData.setReligion(request.background().religion());
        matchData.setCommunity(request.background().community());
        matchData.setCurrentCity(request.locationAndFamily().currentCity());
        matchData.setPrefAgeMin(request.partnerPreferences().minAge());
        matchData.setPrefAgeMax(request.partnerPreferences().maxAge());
        matchData.setPrefLocations(request.partnerPreferences().preferredLocations());
        matchData.setUpdatedAt(Instant.now());

        matchData.setActive(published);
        matchData.setVerified(published);
        matchProfileRepository.save(matchData);

    }

    private void writeEducationAndCareer(Profile profile, OnboardingRequest.EducationAndCareer education) {
        profile.setHighestQualification(education.highestQualification());
        profile.setFieldOfStudy(education.fieldOfStudy());
        profile.setHighSchool(mergeSchool(profile.getHighSchool(), education.highSchool()));
        profile.setSeniorSecondary(mergeSchool(profile.getSeniorSecondary(), education.seniorSecondary()));
        if (education.graduation() != null) profile.setGraduation(education.graduation());
        if (education.qualifications() != null) profile.setQualifications(education.qualifications());

        boolean activitySupplied = education.currentActivity() != null;
        if (activitySupplied) profile.setCurrentActivity(education.currentActivity());
        if (activitySupplied || education.currentCourse() != null) profile.setCurrentCourse(education.currentCourse());
        if (activitySupplied || education.preparingFor() != null) profile.setPreparingFor(education.preparingFor());
        profile.setProfessionDomain(education.professionDomain());
        profile.setProfessionOther(customSelection(education.professionDomain(), education.professionOther(),
                profile.getProfessionOther(), activitySupplied));
        profile.setEmploymentType(education.employmentType());
        profile.setWorkTypeOther(customSelection(education.employmentType(), education.workTypeOther(),
                profile.getWorkTypeOther(), activitySupplied));
        profile.setAnnualIncome(education.annualIncomeInr());
        profile.setAnnualIncomeRange(education.annualIncomeRange());
        profile.setWorkCity(education.workCity());
    }

    private EducationLevel mergeSchool(EducationLevel saved, EducationLevel submitted) {
        if (submitted == null) return saved;
        if (saved == null) return submitted;

        // Update a supplied score as a pair to avoid combining a new type with an old value.
        boolean scoreSupplied = submitted.scoreType() != null || submitted.scoreValue() != null;
        return new EducationLevel(
                submitted.institutionName() == null ? saved.institutionName() : submitted.institutionName(),
                scoreSupplied ? submitted.scoreType() : saved.scoreType(),
                scoreSupplied ? submitted.scoreValue() : saved.scoreValue(),
                submitted.board() == null ? saved.board() : submitted.board(),
                submitted.stream() == null ? saved.stream() : submitted.stream());
    }

    private String customSelection(String selection, String submitted, String saved, boolean activitySupplied) {
        if (!"OTHER".equalsIgnoreCase(selection)) return null;
        return activitySupplied || submitted != null ? submitted : saved;
    }

    private void applyAdditionalProfileFields(Profile profile, OnboardingRequest request) {
        profile.setMotherTongue(request.basicDetails().motherTongue());
        profile.setSubCommunity(request.background().subCommunity());
        profile.setPaternalGotra(request.background().paternalGotra());
        profile.setMaternalGotra(request.background().maternalGotra());
        profile.setSampradaya(request.background().sampradaya());
        var family = request.locationAndFamily();
        profile.setMotherOccupation(family.motherOccupation());
        profile.setSiblings(family.siblings());
        // Older clients omit these fields. An empty list explicitly selects zero siblings.
        if (family.fatherName() != null) {
            profile.setFatherName(family.fatherName().isBlank() ? null : family.fatherName().strip());
        }
        if (family.motherName() != null) {
            profile.setMotherName(family.motherName().isBlank() ? null : family.motherName().strip());
        }
        if (family.siblingDetails() != null) profile.setSiblingDetails(family.siblingDetails());
        if (family.familyMemberCountValue() != null) profile.setFamilyMemberCount(family.familyMemberCountValue());
        profile.setWeekendPreference(request.lifestyle().weekendPreference());
        profile.setCurrentState(family.currentState());
        profile.setNativeDistrict(family.nativeDistrict());
        profile.setRelocationPreference(family.relocationPreference());
    }

    private void applyAdditionalPreferenceFields(
            PartnerPreference prefs, OnboardingRequest.PartnerPreferencesDto request) {
        prefs.setPreferredMaritalStatuses(request.preferredMaritalStatuses());
        prefs.setExcludePaternalGotra(request.excludePaternalGotra());
        prefs.setExcludeMaternalGotra(request.excludeMaternalGotra());
        prefs.setPreferredSubCommunities(request.preferredSubCommunities());
    }
}
