package uk.gov.justice.digital.hmpps.calculatereleasedatesapi.yjp.service

/**
 * The shortest and longest DTO term, in months. Since PCSC (28 June 2022) a DTO can be any length in this range; before
 * that only 4, 6, 8, 10, 12, 18 or 24 months were allowed.
 * https://www.gov.uk/government/publications/police-crime-sentencing-and-courts-bill-2021-factsheets/police-crime-sentencing-and-courts-bill-2021-youth-custodial-sentences-factsheet?googsrc=ai-uk
 *
 * CRDS has no constants for these: it trusts NOMIS sentence lengths. Its 24-month cap on consecutive DTOs is an inline
 * literal in ConsecutiveSentence.getLengthInDays. Kept in YJP for now; candidates to move into CRDS later.
 */
object YjpDtoTermLimits {
  const val MIN_MONTHS = 4
  const val MAX_MONTHS = 24
}
