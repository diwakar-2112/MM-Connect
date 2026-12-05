package com.MM_CONNECT.api.profile;

import com.MM_CONNECT.api.profile.dto.EducationLevel;
import com.MM_CONNECT.api.profile.dto.Qualification;
import com.MM_CONNECT.api.profile.dto.SiblingDetail;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "profiles")
public class Profile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "profile_created_for", length = 20, nullable = false)
    private String profileCreatedFor;

    @Column(name = "full_name", length = 100, nullable = false)
    private String fullName;

    @Column(name = "gender", length = 20, nullable = false)
    private String gender;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Column(name = "height_cm")
    private Integer heightCm;

    @Column(name = "mother_tongue", length = 100)
    private String motherTongue;

    @Column(name = "marital_status", length = 20, nullable = false)
    private String maritalStatus;

    @Column(name = "religion", length = 50)
    private String religion;

    @Column(name = "community", length = 50)
    private String community;

    @Column(name = "sub_community", length = 100)
    private String subCommunity;

    // Required by API validation; nullable in storage for existing profiles.
    @Column(name = "paternal_gotra", length = 100)
    private String paternalGotra;

    @Column(name = "maternal_gotra", length = 100)
    private String maternalGotra;

    @Column(name = "sampradaya", length = 100)
    private String sampradaya;

    @Column(name = "show_community", nullable = false)
    private boolean showCommunity = true;

    @Column(name = "highest_qualification", length = 100)
    private String highestQualification;

    @Column(name = "field_of_study", length = 100)
    private String fieldOfStudy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "high_school", columnDefinition = "jsonb")
    private EducationLevel highSchool;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "senior_secondary", columnDefinition = "jsonb")
    private EducationLevel seniorSecondary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "graduation", columnDefinition = "jsonb")
    private EducationLevel graduation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "qualifications", columnDefinition = "jsonb")
    private List<Qualification> qualifications;

    @Column(name = "current_activity", length = 50)
    private String currentActivity;

    @Column(name = "current_course", length = 200)
    private String currentCourse;

    @Column(name = "preparing_for", length = 200)
    private String preparingFor;

    @Column(name = "profession_domain", length = 100)
    private String professionDomain;

    @Column(name = "profession_other", length = 100)
    private String professionOther;

    @Column(name = "employment_type", length = 50)
    private String employmentType;

    @Column(name = "work_type_other", length = 100)
    private String workTypeOther;

    @Column(name = "annual_income")
    private Long annualIncome;

    @Column(name = "annual_income_range", length = 100)
    private String annualIncomeRange;

    @Column(name = "current_city", length = 100, nullable = false)
    private String currentCity;

    @Column(name = "current_state", length = 100)
    private String currentState;

    @Column(name = "native_place", length = 100)
    private String nativePlace;

    @Column(name = "native_district", length = 100)
    private String nativeDistrict;

    @Column(name = "work_city", length = 100)
    private String workCity;

    @Column(name = "relocation_preference", length = 30)
    private String relocationPreference;

    @Column(name = "family_type", length = 20)
    private String familyType;

    @Column(name = "family_member_count")
    private Integer familyMemberCount;

    @Column(name = "father_name", length = 100)
    private String fatherName;

    @Column(name = "father_occupation", length = 100)
    private String fatherOccupation;

    @Column(name = "mother_name", length = 100)
    private String motherName;

    @Column(name = "mother_occupation", length = 100)
    private String motherOccupation;

    @Column(name = "siblings", length = 30)
    private String siblings;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sibling_details", columnDefinition = "jsonb")
    private List<SiblingDetail> siblingDetails;

    @Column(name = "weekend_preference", length = 100)
    private String weekendPreference;

    @Column(name = "food_preference", length = 30)
    private String foodPreference;

    @Column(name = "smoking", length = 30)
    private String smoking;

    @Column(name = "alcohol", length = 30)
    private String alcohol;

    @JdbcTypeCode(SqlTypes.ARRAY) // Maps to Postgres TEXT[]
    @Column(name = "interests", columnDefinition = "text[]")
    private List<String> interests;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt = Instant.now();

    // Default constructor
    public Profile() {}

    // Getters and Setters
    // (You can use your IDE to Auto-Generate the Getters and Setters here!)

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }

    public String getProfileCreatedFor() { return profileCreatedFor; }
    public void setProfileCreatedFor(String profileCreatedFor) { this.profileCreatedFor = profileCreatedFor; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }

    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }

    public Integer getHeightCm() { return heightCm; }
    public void setHeightCm(Integer heightCm) { this.heightCm = heightCm; }

    public String getMotherTongue() { return motherTongue; }
    public void setMotherTongue(String motherTongue) { this.motherTongue = motherTongue; }

    public String getMaritalStatus() { return maritalStatus; }
    public void setMaritalStatus(String maritalStatus) { this.maritalStatus = maritalStatus; }

    public String getReligion() { return religion; }
    public void setReligion(String religion) { this.religion = religion; }

    public String getCommunity() { return community; }
    public void setCommunity(String community) { this.community = community; }

    public String getSubCommunity() { return subCommunity; }
    public void setSubCommunity(String subCommunity) { this.subCommunity = subCommunity; }

    public String getPaternalGotra() { return paternalGotra; }
    public void setPaternalGotra(String paternalGotra) { this.paternalGotra = paternalGotra; }

    public String getMaternalGotra() { return maternalGotra; }
    public void setMaternalGotra(String maternalGotra) { this.maternalGotra = maternalGotra; }

    public String getSampradaya() { return sampradaya; }
    public void setSampradaya(String sampradaya) { this.sampradaya = sampradaya; }

    public boolean isShowCommunity() { return showCommunity; }
    public void setShowCommunity(boolean showCommunity) { this.showCommunity = showCommunity; }

    public String getHighestQualification() { return highestQualification; }
    public void setHighestQualification(String highestQualification) { this.highestQualification = highestQualification; }

    public String getFieldOfStudy() { return fieldOfStudy; }
    public void setFieldOfStudy(String fieldOfStudy) { this.fieldOfStudy = fieldOfStudy; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public EducationLevel getHighSchool() { return highSchool; }
    public void setHighSchool(EducationLevel highSchool) { this.highSchool = highSchool; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public EducationLevel getSeniorSecondary() { return seniorSecondary; }
    public void setSeniorSecondary(EducationLevel seniorSecondary) { this.seniorSecondary = seniorSecondary; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public EducationLevel getGraduation() { return graduation; }
    public void setGraduation(EducationLevel graduation) { this.graduation = graduation; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public List<Qualification> getQualifications() { return qualifications; }
    public void setQualifications(List<Qualification> qualifications) { this.qualifications = qualifications; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getCurrentActivity() { return currentActivity; }
    public void setCurrentActivity(String currentActivity) { this.currentActivity = currentActivity; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getCurrentCourse() { return currentCourse; }
    public void setCurrentCourse(String currentCourse) { this.currentCourse = currentCourse; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getPreparingFor() { return preparingFor; }
    public void setPreparingFor(String preparingFor) { this.preparingFor = preparingFor; }

    public String getProfessionDomain() { return professionDomain; }
    public void setProfessionDomain(String professionDomain) { this.professionDomain = professionDomain; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getProfessionOther() { return professionOther; }
    public void setProfessionOther(String professionOther) { this.professionOther = professionOther; }

    public String getEmploymentType() { return employmentType; }
    public void setEmploymentType(String employmentType) { this.employmentType = employmentType; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getWorkTypeOther() { return workTypeOther; }
    public void setWorkTypeOther(String workTypeOther) { this.workTypeOther = workTypeOther; }

    public Long getAnnualIncome() { return annualIncome; }
    public void setAnnualIncome(Long annualIncome) { this.annualIncome = annualIncome; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getAnnualIncomeRange() { return annualIncomeRange; }
    public void setAnnualIncomeRange(String annualIncomeRange) { this.annualIncomeRange = annualIncomeRange; }

    public String getCurrentCity() { return currentCity; }
    public void setCurrentCity(String currentCity) { this.currentCity = currentCity; }

    public String getCurrentState() { return currentState; }
    public void setCurrentState(String currentState) { this.currentState = currentState; }

    public String getNativePlace() { return nativePlace; }
    public void setNativePlace(String nativePlace) { this.nativePlace = nativePlace; }

    public String getNativeDistrict() { return nativeDistrict; }
    public void setNativeDistrict(String nativeDistrict) { this.nativeDistrict = nativeDistrict; }

    public String getWorkCity() { return workCity; }
    public void setWorkCity(String workCity) { this.workCity = workCity; }

    public String getRelocationPreference() { return relocationPreference; }
    public void setRelocationPreference(String relocationPreference) { this.relocationPreference = relocationPreference; }

    public String getFamilyType() { return familyType; }
    public void setFamilyType(String familyType) { this.familyType = familyType; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Integer getFamilyMemberCount() { return familyMemberCount; }
    public void setFamilyMemberCount(Integer familyMemberCount) { this.familyMemberCount = familyMemberCount; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getFatherName() { return fatherName; }
    public void setFatherName(String fatherName) { this.fatherName = fatherName; }

    public String getFatherOccupation() { return fatherOccupation; }
    public void setFatherOccupation(String fatherOccupation) { this.fatherOccupation = fatherOccupation; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getMotherName() { return motherName; }
    public void setMotherName(String motherName) { this.motherName = motherName; }

    public String getMotherOccupation() { return motherOccupation; }
    public void setMotherOccupation(String motherOccupation) { this.motherOccupation = motherOccupation; }

    public String getSiblings() { return siblings; }
    public void setSiblings(String siblings) { this.siblings = siblings; }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public List<SiblingDetail> getSiblingDetails() { return siblingDetails; }
    public void setSiblingDetails(List<SiblingDetail> siblingDetails) { this.siblingDetails = siblingDetails; }

    public String getWeekendPreference() { return weekendPreference; }
    public void setWeekendPreference(String weekendPreference) { this.weekendPreference = weekendPreference; }

    public String getFoodPreference() { return foodPreference; }
    public void setFoodPreference(String foodPreference) { this.foodPreference = foodPreference; }

    public String getSmoking() { return smoking; }
    public void setSmoking(String smoking) { this.smoking = smoking; }

    public String getAlcohol() { return alcohol; }
    public void setAlcohol(String alcohol) { this.alcohol = alcohol; }

    public List<String> getInterests() { return interests; }
    public void setInterests(List<String> interests) { this.interests = interests; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
