import re
import pandas as pd

DOSAGE_FORM_MAP = {
    'Oral tablet': ['TABLET'],
    'Dispersible or film-coated tablet': ['TABLET'],
    'Oral capsule': ['CAPSULE'],
    'Oral capsule/tablet': ['CAPSULE', 'TABLET'],
    'Oral tablet / granules': ['TABLET', 'ORAL_GRANULES'],
    'Oral solution': ['ORAL_SOLUTION'],
    'SC injection': ['SC_INJECTION'],
    'SC injection (pre-filled)': ['SC_INJECTION'],
    'SC injection (every 2 weeks)': ['SC_INJECTION'],
    'SC injection given by a clinician': ['SC_INJECTION'],
    'SC pen': ['SC_PEN'],
    'SC pre-filled pen / syringe': ['SC_PEN'],
    'SC pre-filled syringe / pen': ['SC_PEN'],
    'SC pen / cartridge / vial': ['SC_PEN', 'SC_INJECTION'],
    'IV infusion': ['IV_INFUSION'],
    'Continuous IV infusion': ['IV_INFUSION'],
    'IV injection': ['IV_INJECTION'],
    'SC/IV injection': ['SC_INJECTION', 'IV_INJECTION'],
    'SC or IV infusion': ['SC_INJECTION', 'IV_INFUSION'],
    'IM injection': ['IM_INJECTION'],
    'Inhaled (nebulised)': ['INHALATION'],
    'Depot implant (SC)': ['IMPLANT']
}

def derive_generic_name(display_name: str) -> str:
    # Strip bracketed qualifiers, e.g. "Sildenafil (PAH strength)" -> "sildenafil"
    # Also strip extra whitespace
    cleaned = re.sub(r'\(.*?\)', '', display_name).strip().lower()
    return cleaned

def escape_sql(val):
    if val is None or pd.isna(val):
        return "NULL"
    s = str(val).replace("'", "''")
    return f"'{s}'"

def main():
    excel_path = "data/Medicines_Data.xlsx"
    csv_path = "data/medicine_catalog_clean.csv"
    sql_path = "src/main/resources/db/migration/V3__seed_medicine_catalog.sql"

    df = pd.read_excel(excel_path)
    print(f"Loaded {len(df)} rows from {excel_path}")

    # Verify form / route mapping
    unmapped = set()
    for form in df['Form / route'].dropna().unique():
        if form not in DOSAGE_FORM_MAP:
            unmapped.add(form)
    if unmapped:
        raise ValueError(f"Unmapped dosage forms encountered: {unmapped}")

    clean_rows = []
    sql_statements = []

    sql_statements.append("-- ============================================================================")
    sql_statements.append("-- CAPSULE V3 Medicine Catalog Seed Data")
    sql_statements.append("-- ============================================================================\n")

    combination_list = []

    for _, row in df.iterrows():
        code = str(row['ID']).strip()
        display_name = str(row['Medicine (INN)']).strip()
        generic_name = derive_generic_name(display_name)
        category = str(row['Category']).strip()
        indication_group = str(row['Diagnosis / indication group']).strip() if pd.notna(row['Diagnosis / indication group']) else None
        drug_class = str(row['Drug class']).strip() if pd.notna(row['Drug class']) else None
        example_brand = str(row['Example brand (recognition only)']).strip() if pd.notna(row['Example brand (recognition only)']) else None
        form_description = str(row['Form / route']).strip()
        handling_class = str(row['CAPSULE handling class']).strip()

        raw_nmra = str(row['NMRA registered in Sri Lanka? (Y / N / Unknown)']).strip()
        if raw_nmra.upper() == 'Y':
            nmra_status = 'REGISTERED'
        elif raw_nmra.upper() == 'N':
            nmra_status = 'NOT_REGISTERED'
        else:
            nmra_status = 'UNKNOWN'

        # Set is_combination for combination products (names containing "/" or "+")
        # Per ASSUMPTIONS.md #2 and #3, RAR-04 Agalsidase alfa / beta is treated as single combined entry but not a combination drug (is_combination=false)
        # CVD-01 (Sacubitril/valsartan) and RAR-01 (Elexacaftor + tezacaftor + ivacaftor) are combination products
        if code in ['CVD-01', 'RAR-01']:
            is_combination = True
        elif code == 'RAR-04':
            is_combination = False # Single combined catalog entry representing both variants, not a fixed-dose combination product
        else:
            is_combination = ('/' in display_name or '+' in display_name)

        if is_combination:
            combination_list.append((code, display_name, generic_name))

        allowed_forms = DOSAGE_FORM_MAP[form_description]

        clean_rows.append({
            'code': code,
            'generic_name': generic_name,
            'display_name': display_name,
            'category': category,
            'indication_group': indication_group,
            'drug_class': drug_class,
            'example_brand': example_brand,
            'form_description': form_description,
            'handling_class': handling_class,
            'nmra_status': nmra_status,
            'is_combination': is_combination,
            'active': True,
            'allowed_dosage_forms': ';'.join(allowed_forms)
        })

        # Generate SQL
        sql = f"""INSERT INTO medicine_catalog (
    code, generic_name, display_name, category, indication_group,
    drug_class, example_brand, form_description, handling_class,
    nmra_status, is_combination, active
) VALUES (
    {escape_sql(code)}, {escape_sql(generic_name)}, {escape_sql(display_name)}, {escape_sql(category)}, {escape_sql(indication_group)},
    {escape_sql(drug_class)}, {escape_sql(example_brand)}, {escape_sql(form_description)}, {escape_sql(handling_class)},
    {escape_sql(nmra_status)}, {'TRUE' if is_combination else 'FALSE'}, TRUE
);"""
        sql_statements.append(sql)

        for form in allowed_forms:
            form_sql = f"""INSERT INTO medicine_catalog_dosage_forms (catalog_id, dosage_form)
SELECT id, '{form}' FROM medicine_catalog WHERE code = '{code}';"""
            sql_statements.append(form_sql)
        sql_statements.append("")

    clean_df = pd.DataFrame(clean_rows)
    clean_df.to_csv(csv_path, index=False)
    print(f"Saved clean CSV to {csv_path} with {len(clean_df)} records.")

    with open(sql_path, "w", encoding="utf-8") as f:
        f.write("\n".join(sql_statements))
    print(f"Saved seed SQL to {sql_path} with {len(sql_statements)} statements.")

    print("\n--- COMBINATION PRODUCTS IDENTIFIED ---")
    for c_code, c_disp, c_gen in combination_list:
        print(f"  Code: {c_code} | INN: {c_disp} | Generic: {c_gen}")
    print("---------------------------------------\n")

if __name__ == '__main__':
    main()
