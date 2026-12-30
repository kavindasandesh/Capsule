-- ============================================================================
-- CAPSULE V3 Medicine Catalog Seed Data
-- ============================================================================

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-01', 'trastuzumab', 'Trastuzumab', 'Oncology', 'Breast cancer - HER2-positive (also HER2+ gastric cancer)',
    'HER2-targeted monoclonal antibody', 'Herceptin', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-01';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-02', 'pertuzumab', 'Pertuzumab', 'Oncology', 'Breast cancer - HER2-positive (metastatic first line; adjuvant)',
    'HER2-targeted monoclonal antibody', 'Perjeta', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-02';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-03', 'trastuzumab emtansine', 'Trastuzumab emtansine', 'Oncology', 'Breast cancer - HER2-positive',
    'Antibody-drug conjugate', 'Kadcyla', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-03';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-04', 'fulvestrant', 'Fulvestrant', 'Oncology', 'Breast cancer - hormone-receptor positive, metastatic',
    'Oestrogen-receptor degrader', 'Faslodex', 'IM injection', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IM_INJECTION' FROM medicine_catalog WHERE code = 'ONC-04';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-05', 'palbociclib', 'Palbociclib', 'Oncology', 'Breast cancer - HR+/HER2- metastatic',
    'CDK4/6 inhibitor', 'Ibrance', 'Oral capsule/tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-05';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-05';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-06', 'ribociclib', 'Ribociclib', 'Oncology', 'Breast cancer - HR+/HER2- metastatic',
    'CDK4/6 inhibitor', 'Kisqali', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-06';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-07', 'olaparib', 'Olaparib', 'Oncology', 'Breast cancer (adjuvant, germline BRCA+); ovarian cancer (BRCA+ maintenance)',
    'PARP inhibitor', 'Lynparza', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-07';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-08', 'lapatinib', 'Lapatinib', 'Oncology', 'Breast cancer - HER2-positive, second line',
    'HER2/EGFR tyrosine kinase inhibitor', 'Tykerb', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-08';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-09', 'gefitinib', 'Gefitinib', 'Oncology', 'Lung cancer - EGFR-mutant non-small-cell (first line)',
    'EGFR tyrosine kinase inhibitor', 'Iressa', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-09';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-10', 'erlotinib', 'Erlotinib', 'Oncology', 'Lung cancer - EGFR-mutant non-small-cell (first line)',
    'EGFR tyrosine kinase inhibitor', 'Tarceva', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-10';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-11', 'osimertinib', 'Osimertinib', 'Oncology', 'Lung cancer - EGFR-mutant non-small-cell (adjuvant and metastatic)',
    '3rd-generation EGFR inhibitor', 'Tagrisso', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-11';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-12', 'crizotinib', 'Crizotinib', 'Oncology', 'Lung cancer - ALK-positive non-small-cell',
    'ALK inhibitor', 'Xalkori', 'Oral capsule', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-12';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-13', 'ceritinib', 'Ceritinib', 'Oncology', 'Lung cancer - ALK-positive non-small-cell',
    'ALK inhibitor', 'Zykadia', 'Oral capsule/tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-13';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-13';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-14', 'pembrolizumab', 'Pembrolizumab', 'Oncology', 'Lung (NSCLC), cervical, colorectal (first line); melanoma and others',
    'PD-1 immune checkpoint inhibitor', 'Keytruda', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-14';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-15', 'atezolizumab', 'Atezolizumab', 'Oncology', 'Lung cancer - non-small-cell (metastatic)',
    'PD-L1 immune checkpoint inhibitor', 'Tecentriq', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-15';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-16', 'cemiplimab', 'Cemiplimab', 'Oncology', 'Lung cancer - non-small-cell (metastatic)',
    'PD-1 immune checkpoint inhibitor', 'Libtayo', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-16';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-17', 'nivolumab', 'Nivolumab', 'Oncology', 'Melanoma; lung; kidney; other cancers',
    'PD-1 immune checkpoint inhibitor', 'Opdivo', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-17';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-18', 'bevacizumab', 'Bevacizumab', 'Oncology', 'Ovarian, colorectal, cervical and lung cancers',
    'VEGF-targeted monoclonal antibody', 'Avastin', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-18';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-19', 'abiraterone', 'Abiraterone', 'Oncology', 'Prostate cancer - metastatic (hormone-sensitive and castration-resistant)',
    'CYP17 inhibitor (hormonal therapy)', 'Zytiga', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-19';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-20', 'enzalutamide', 'Enzalutamide', 'Oncology', 'Prostate cancer - metastatic castration-resistant',
    'Androgen-receptor inhibitor', 'Xtandi', 'Oral capsule/tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-20';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-20';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-21', 'cabazitaxel', 'Cabazitaxel', 'Oncology', 'Prostate cancer - castration-resistant after docetaxel',
    'Taxane chemotherapy', 'Jevtana', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-21';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-22', 'goserelin', 'Goserelin', 'Oncology', 'Prostate cancer - adjuvant to radiotherapy',
    'GnRH agonist', 'Zoladex', 'Depot implant (SC)', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IMPLANT' FROM medicine_catalog WHERE code = 'ONC-22';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-23', 'rituximab', 'Rituximab', 'Oncology', 'Non-Hodgkin and follicular lymphoma (also used for multiple sclerosis)',
    'CD20 monoclonal antibody', 'MabThera / Rituxan', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-23';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-24', 'bortezomib', 'Bortezomib', 'Oncology', 'Multiple myeloma',
    'Proteasome inhibitor', 'Velcade', 'SC/IV injection', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'ONC-24';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INJECTION' FROM medicine_catalog WHERE code = 'ONC-24';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-25', 'lenalidomide', 'Lenalidomide', 'Oncology', 'Multiple myeloma (transplant-ineligible, first line)',
    'Immunomodulatory drug (thalidomide analogue)', 'Revlimid', 'Oral capsule', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-25';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-26', 'pomalidomide', 'Pomalidomide', 'Oncology', 'Multiple myeloma (relapsed / second line)',
    'Immunomodulatory drug (thalidomide analogue)', 'Pomalyst / Imnovid', 'Oral capsule', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-26';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-27', 'nilotinib', 'Nilotinib', 'Oncology', 'Chronic myeloid leukaemia - imatinib-resistant',
    'BCR-ABL tyrosine kinase inhibitor', 'Tasigna', 'Oral capsule', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-27';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-28', 'dasatinib', 'Dasatinib', 'Oncology', 'Chronic myeloid leukaemia - imatinib-resistant',
    'BCR-ABL tyrosine kinase inhibitor', 'Sprycel', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-28';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-29', 'azacitidine', 'Azacitidine', 'Oncology', 'Acute myeloid leukaemia',
    'Hypomethylating agent', 'Vidaza', 'SC/IV injection', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'ONC-29';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INJECTION' FROM medicine_catalog WHERE code = 'ONC-29';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-30', 'decitabine', 'Decitabine', 'Oncology', 'Acute myeloid leukaemia',
    'Hypomethylating agent', 'Dacogen', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-30';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-31', 'ibrutinib', 'Ibrutinib', 'Oncology', 'Chronic lymphocytic leukaemia',
    'BTK inhibitor', 'Imbruvica', 'Oral capsule/tablet', 'A',
    'NOT_REGISTERED', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-31';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-31';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-32', 'sunitinib', 'Sunitinib', 'Oncology', 'Kidney cancer (renal cell carcinoma); GIST',
    'Multi-targeted tyrosine kinase inhibitor', 'Sutent', 'Oral capsule', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-32';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-33', 'pazopanib', 'Pazopanib', 'Oncology', 'Kidney cancer (renal cell carcinoma); soft-tissue sarcoma',
    'Multi-targeted tyrosine kinase inhibitor', 'Votrient', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-33';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-34', 'everolimus', 'Everolimus', 'Oncology', 'Kidney cancer - advanced, second line',
    'mTOR inhibitor', 'Afinitor', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-34';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-35', 'sorafenib', 'Sorafenib', 'Oncology', 'Liver cancer (hepatocellular carcinoma)',
    'Multi-targeted tyrosine kinase inhibitor', 'Nexavar', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-35';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-36', 'lenvatinib', 'Lenvatinib', 'Oncology', 'Thyroid cancer - radioiodine-refractory',
    'Multi-targeted tyrosine kinase inhibitor', 'Lenvima', 'Oral capsule', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'ONC-36';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-37', 'regorafenib', 'Regorafenib', 'Oncology', 'Colorectal cancer - treatment-refractory metastatic',
    'Multi-targeted tyrosine kinase inhibitor', 'Stivarga', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'ONC-37';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-38', 'cetuximab', 'Cetuximab', 'Oncology', 'Colorectal (RAS wild-type); head and neck cancer',
    'EGFR monoclonal antibody', 'Erbitux', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-38';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-39', 'panitumumab', 'Panitumumab', 'Oncology', 'Colorectal cancer (RAS wild-type)',
    'EGFR monoclonal antibody', 'Vectibix', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-39';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-40', 'nab-paclitaxel', 'Nab-paclitaxel', 'Oncology', 'Pancreatic cancer - unresectable',
    'Taxane chemotherapy (albumin-bound)', 'Abraxane', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-40';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-41', 'topotecan', 'Topotecan', 'Oncology', 'Cervical cancer (second line); ovarian cancer',
    'Topoisomerase inhibitor chemotherapy', 'Hycamtin', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-41';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-42', 'trabectedin', 'Trabectedin', 'Oncology', 'Soft-tissue sarcoma - second line',
    'Alkylating chemotherapy', 'Yondelis', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'ONC-42';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-43', 'pegfilgrastim', 'Pegfilgrastim', 'Oncology', 'Chemotherapy-induced neutropenia (supportive care)',
    'Long-acting G-CSF', 'Neulasta', 'SC injection (pre-filled)', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'ONC-43';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'ONC-44', 'filgrastim', 'Filgrastim', 'Oncology', 'Chemotherapy-induced neutropenia (supportive care)',
    'Short-acting G-CSF', 'Neupogen', 'SC injection', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'ONC-44';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-01', 'sacubitril/valsartan', 'Sacubitril/valsartan', 'Cardiovascular', 'Heart failure with reduced ejection fraction',
    'Angiotensin receptor-neprilysin inhibitor', 'Entresto', 'Oral tablet', 'A',
    'UNKNOWN', TRUE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-01';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-02', 'dapagliflozin', 'Dapagliflozin', 'Cardiovascular', 'Heart failure with reduced ejection fraction (also type 2 diabetes, kidney disease)',
    'SGLT2 inhibitor', 'Farxiga', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-02';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-03', 'empagliflozin', 'Empagliflozin', 'Cardiovascular', 'Heart failure with reduced ejection fraction (also type 2 diabetes, kidney disease)',
    'SGLT2 inhibitor', 'Jardiance', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-03';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-04', 'rivaroxaban', 'Rivaroxaban', 'Cardiovascular', 'Atrial fibrillation (stroke prevention); venous thromboembolism',
    'Direct oral anticoagulant (DOAC)', 'Xarelto', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-04';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-05', 'apixaban', 'Apixaban', 'Cardiovascular', 'Atrial fibrillation (stroke prevention); venous thromboembolism',
    'Direct oral anticoagulant (DOAC)', 'Eliquis', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-05';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-06', 'dabigatran', 'Dabigatran', 'Cardiovascular', 'Atrial fibrillation (stroke prevention); venous thromboembolism',
    'Direct oral anticoagulant (DOAC)', 'Pradaxa', 'Oral capsule', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'CVD-06';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-07', 'edoxaban', 'Edoxaban', 'Cardiovascular', 'Atrial fibrillation (stroke prevention); venous thromboembolism',
    'Direct oral anticoagulant (DOAC)', 'Lixiana / Savaysa', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-07';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-08', 'evolocumab', 'Evolocumab', 'Cardiovascular', 'High cholesterol - primary, familial or mixed dyslipidaemia despite maximal statins',
    'PCSK9 inhibitor', 'Repatha', 'SC injection (every 2 weeks)', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'CVD-08';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-09', 'alirocumab', 'Alirocumab', 'Cardiovascular', 'High cholesterol - primary, familial or mixed dyslipidaemia despite maximal statins',
    'PCSK9 inhibitor', 'Praluent', 'SC injection (every 2 weeks)', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'CVD-09';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-10', 'inclisiran', 'Inclisiran', 'Cardiovascular', 'High cholesterol - primary or mixed dyslipidaemia',
    'siRNA lipid-lowering therapy', 'Leqvio', 'SC injection given by a clinician', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'CVD-10';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-11', 'tafamidis', 'Tafamidis', 'Cardiovascular', 'Transthyretin amyloid cardiomyopathy (rare)',
    'Transthyretin stabiliser', 'Vyndaqel', 'Oral capsule', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'CAPSULE' FROM medicine_catalog WHERE code = 'CVD-11';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-12', 'bosentan', 'Bosentan', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'Endothelin receptor antagonist', 'Tracleer', 'Oral tablet', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-12';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-13', 'ambrisentan', 'Ambrisentan', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'Endothelin receptor antagonist', 'Volibris / Letairis', 'Oral tablet', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-13';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-14', 'macitentan', 'Macitentan', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'Endothelin receptor antagonist', 'Opsumit', 'Oral tablet', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-14';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-15', 'sildenafil', 'Sildenafil (PAH strength)', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'PDE5 inhibitor', 'Revatio', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-15';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-16', 'tadalafil', 'Tadalafil (PAH strength)', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'PDE5 inhibitor', 'Adcirca', 'Oral tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-16';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-17', 'riociguat', 'Riociguat', 'Cardiovascular', 'Pulmonary arterial hypertension; chronic thromboembolic pulmonary hypertension (rare)',
    'Soluble guanylate cyclase stimulator', 'Adempas', 'Oral tablet', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-17';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-18', 'selexipag', 'Selexipag', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'Prostacyclin-receptor agonist', 'Uptravi', 'Oral tablet', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'CVD-18';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-19', 'treprostinil', 'Treprostinil', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'Prostacyclin analogue', 'Remodulin', 'SC or IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'CVD-19';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'CVD-19';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-20', 'iloprost', 'Iloprost', 'Cardiovascular', 'Pulmonary arterial hypertension (rare)',
    'Prostacyclin analogue', 'Ventavis', 'Inhaled (nebulised)', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'INHALATION' FROM medicine_catalog WHERE code = 'CVD-20';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'CVD-21', 'epoprostenol', 'Epoprostenol', 'Cardiovascular', 'Pulmonary arterial hypertension - severe (rare)',
    'Prostacyclin analogue', 'Flolan', 'Continuous IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'CVD-21';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'HAE-01', 'deferasirox', 'Deferasirox', 'Haematology', 'Thalassaemia and sickle-cell disease - transfusional iron overload',
    'Oral iron chelator', 'Exjade / Jadenu', 'Dispersible or film-coated tablet', 'A',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'HAE-01';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'HAE-02', 'emicizumab', 'Emicizumab', 'Haematology', 'Haemophilia A',
    'Bispecific monoclonal antibody', 'Hemlibra', 'SC injection', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'HAE-02';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'HAE-03', 'coagulation factor viii', 'Coagulation factor VIII (recombinant)', 'Haematology', 'Haemophilia A',
    'Clotting-factor concentrate', 'Various', 'IV injection', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INJECTION' FROM medicine_catalog WHERE code = 'HAE-03';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'HAE-04', 'coagulation factor ix', 'Coagulation factor IX (recombinant)', 'Haematology', 'Haemophilia B',
    'Clotting-factor concentrate', 'Various', 'IV injection', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INJECTION' FROM medicine_catalog WHERE code = 'HAE-04';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-01', 'elexacaftor + tezacaftor + ivacaftor', 'Elexacaftor + tezacaftor + ivacaftor', 'Rare genetic / metabolic', 'Cystic fibrosis (rare)',
    'CFTR modulator combination', 'Trikafta / Kaftrio', 'Oral tablet / granules', 'A',
    'UNKNOWN', TRUE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'RAR-01';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'ORAL_GRANULES' FROM medicine_catalog WHERE code = 'RAR-01';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-02', 'imiglucerase', 'Imiglucerase (enzyme replacement)', 'Rare genetic / metabolic', 'Gaucher disease (rare lysosomal storage disorder)',
    'Enzyme replacement therapy', 'Cerezyme', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'RAR-02';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-03', 'alglucosidase alfa', 'Alglucosidase alfa (enzyme replacement)', 'Rare genetic / metabolic', 'Pompe disease (rare)',
    'Enzyme replacement therapy', 'Myozyme / Lumizyme', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'RAR-03';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-04', 'agalsidase alfa / beta', 'Agalsidase alfa / beta (enzyme replacement)', 'Rare genetic / metabolic', 'Fabry disease (rare)',
    'Enzyme replacement therapy', 'Replagal / Fabrazyme', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'RAR-04';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-05', 'laronidase', 'Laronidase (enzyme replacement)', 'Rare genetic / metabolic', 'Mucopolysaccharidosis type I (rare)',
    'Enzyme replacement therapy', 'Aldurazyme', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'RAR-05';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-06', 'idursulfase', 'Idursulfase (enzyme replacement)', 'Rare genetic / metabolic', 'Mucopolysaccharidosis type II (rare)',
    'Enzyme replacement therapy', 'Elaprase', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'RAR-06';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-07', 'galsulfase', 'Galsulfase (enzyme replacement)', 'Rare genetic / metabolic', 'Mucopolysaccharidosis type VI (rare)',
    'Enzyme replacement therapy', 'Naglazyme', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'RAR-07';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'RAR-08', 'risdiplam', 'Risdiplam', 'Rare genetic / metabolic', 'Spinal muscular atrophy (rare)',
    'SMN2 splicing modifier', 'Evrysdi', 'Oral solution', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'ORAL_SOLUTION' FROM medicine_catalog WHERE code = 'RAR-08';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'IMM-01', 'adalimumab', 'Adalimumab', 'Immunology', 'Moderate-to-severe psoriasis; second-line severe inflammatory autoimmune disorders (e.g. ankylosing spondylitis, Crohn disease)',
    'TNF-alpha inhibitor', 'Humira', 'SC pre-filled pen / syringe', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_PEN' FROM medicine_catalog WHERE code = 'IMM-01';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'IMM-02', 'ustekinumab', 'Ustekinumab', 'Immunology', 'Moderate-to-severe psoriasis',
    'IL-12/23 inhibitor', 'Stelara', 'SC pre-filled syringe / pen', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_PEN' FROM medicine_catalog WHERE code = 'IMM-02';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'NEU-01', 'rituximab', 'Rituximab (off-label for MS)', 'Neurology', 'Multiple sclerosis',
    'CD20 monoclonal antibody', 'MabThera / Rituxan', 'IV infusion', 'C',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'IV_INFUSION' FROM medicine_catalog WHERE code = 'NEU-01';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'NEU-02', 'cladribine', 'Cladribine (oral, MS)', 'Neurology', 'Multiple sclerosis',
    'Purine-analogue immunosuppressant', 'Mavenclad', 'Oral tablet', 'D',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'TABLET' FROM medicine_catalog WHERE code = 'NEU-02';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'NEU-03', 'glatiramer acetate', 'Glatiramer acetate', 'Neurology', 'Multiple sclerosis',
    'Immunomodulator', 'Copaxone', 'SC injection', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'NEU-03';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'END-01', 'semaglutide', 'Semaglutide', 'Endocrine / diabetes', 'Type 2 diabetes with cardiovascular or kidney disease and obesity',
    'GLP-1 receptor agonist', 'Ozempic', 'SC pen', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_PEN' FROM medicine_catalog WHERE code = 'END-01';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'END-02', 'dulaglutide', 'Dulaglutide', 'Endocrine / diabetes', 'Type 2 diabetes with cardiovascular or kidney disease and obesity',
    'GLP-1 receptor agonist', 'Trulicity', 'SC pen', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_PEN' FROM medicine_catalog WHERE code = 'END-02';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'END-03', 'liraglutide', 'Liraglutide', 'Endocrine / diabetes', 'Type 2 diabetes with cardiovascular or kidney disease and obesity',
    'GLP-1 receptor agonist', 'Victoza', 'SC pen', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_PEN' FROM medicine_catalog WHERE code = 'END-03';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'END-04', 'tirzepatide', 'Tirzepatide', 'Endocrine / diabetes', 'Type 2 diabetes with cardiovascular or kidney disease and obesity',
    'GLP-1 / GIP dual receptor agonist', 'Mounjaro', 'SC pen', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_PEN' FROM medicine_catalog WHERE code = 'END-04';

INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    'END-05', 'insulin - rapid-acting analogues', 'Insulin - rapid-acting analogues', 'Endocrine / diabetes', 'Type 1, type 2 and gestational diabetes',
    'Insulin analogue', 'Various', 'SC pen / cartridge / vial', 'B',
    'UNKNOWN', FALSE, TRUE
);
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_PEN' FROM medicine_catalog WHERE code = 'END-05';
INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, 'SC_INJECTION' FROM medicine_catalog WHERE code = 'END-05';
