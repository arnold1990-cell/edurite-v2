-- General career descriptions only. Programme requirements and student alignment
-- remain separate evidence; existing institution-managed catalogue rows are preserved.
INSERT INTO careers (id, created_at, updated_at, title, description, industry)
SELECT gen_random_uuid(), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
       catalogue.title, catalogue.description, catalogue.industry
FROM (VALUES
    ('Software Engineer', 'Design, develop and maintain software applications and systems.', 'Technology'),
    ('Data Analyst', 'Explore data and communicate findings to support informed decisions.', 'Technology'),
    ('Data Scientist', 'Use statistics, programming and analytical models to investigate data and solve problems.', 'Technology'),
    ('Cybersecurity Analyst', 'Investigate security risks and help protect digital systems and information.', 'Technology'),
    ('Civil Engineer', 'Plan, design and help deliver infrastructure such as buildings, roads and water systems.', 'Engineering'),
    ('Mechanical Engineer', 'Design, analyse and improve mechanical systems and equipment.', 'Engineering'),
    ('Electrical Engineer', 'Design and evaluate electrical equipment, power systems and electronic applications.', 'Engineering'),
    ('Chemical Engineer', 'Develop and improve processes that transform materials into useful products.', 'Engineering'),
    ('Doctor', 'Assess health concerns and provide medical care as a qualified and registered practitioner.', 'Health Sciences'),
    ('Nurse', 'Provide patient care, monitor health and support people through treatment and recovery.', 'Health Sciences'),
    ('Pharmacist', 'Support the safe preparation, supply and use of medicines.', 'Health Sciences'),
    ('Physiotherapist', 'Help people improve movement and physical function through assessment and rehabilitation.', 'Health Sciences'),
    ('Accountant', 'Prepare and interpret financial records and support financial reporting.', 'Business'),
    ('Financial Analyst', 'Analyse financial information to support planning and business decisions.', 'Business'),
    ('Marketing Specialist', 'Research audiences and plan communication and marketing activities.', 'Business'),
    ('Human Resources Specialist', 'Support recruitment, employee development and workplace processes.', 'Business'),
    ('Primary School Teacher', 'Plan lessons and support foundational learning and development.', 'Education'),
    ('Secondary School Teacher', 'Teach subject knowledge and support learners through secondary education.', 'Education'),
    ('Early Childhood Educator', 'Support young children through age-appropriate learning and development activities.', 'Education'),
    ('Learning Designer', 'Design learning materials and educational experiences for different audiences.', 'Education')
) AS catalogue(title, description, industry)
WHERE NOT EXISTS (
    SELECT 1 FROM careers existing WHERE LOWER(existing.title) = LOWER(catalogue.title)
);
