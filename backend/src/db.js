import crypto from "node:crypto";
import { computePyqContentHash } from "./security.js";

const SEED_EXAMS = [
  {
    id: "tnpsc",
    name: "TNPSC",
    fullName: "TNPSC Group I & II Combined Civil Services",
    group: "STATE_CENTRAL",
    difficulty: "HIGH",
    durationLabel: "3 Hours",
    totalMarks: "300 Marks (200 Qs)",
    negativeMarking: "No negative marking",
    marksPerCorrect: 1.5,
    negativeMarkPerWrong: 0.0,
    isPatternVerified: true,
    patternSummary: "Prelims (General Studies + Aptitude & Mental Ability), Mains Descriptive, Interview.",
    subjects: ["Indian Polity", "TN History & Culture", "General Science", "Aptitude", "Current Affairs"],
    syllabus: {
      "Indian Polity": ["Constitution Preamble & Salient Features", "Fundamental Rights & DPSP", "Panchayati Raj"],
      "TN History & Culture": ["Sangam Literature & Epigraphy", "Justice Party", "Thirukkural Administrative Ethics"],
    },
    pyqCount: 3,
  },
  {
    id: "upsc",
    name: "UPSC",
    fullName: "UPSC Civil Services Examination (IAS / IPS)",
    group: "CIVIL_SERVICES",
    difficulty: "VERY_HIGH",
    durationLabel: "2 Hours / Paper",
    totalMarks: "200 Marks (GS I) + 200 (CSAT)",
    negativeMarking: "1/3rd mark deducted per wrong answer",
    marksPerCorrect: 2.0,
    negativeMarkPerWrong: 0.67,
    isPatternVerified: true,
    patternSummary: "Prelims (GS Paper I + CSAT Qualifying), 9 Mains Papers, Personality Test.",
    subjects: ["Modern History", "Polity & Governance", "Indian Economy", "Environment & Ecology", "Geography"],
    syllabus: {
      "Polity & Governance": ["Parliamentary Committees", "Federalism"],
      "Indian Economy": ["Monetary Policy & RBI Tools", "Fiscal Deficit"],
    },
    pyqCount: 2,
  },
  {
    id: "ssc",
    name: "SSC",
    fullName: "SSC CGL & CHSL Tier I / II",
    group: "STATE_CENTRAL",
    difficulty: "MODERATE",
    durationLabel: "60 Mins (Tier I)",
    totalMarks: "200 Marks (100 Qs)",
    negativeMarking: "0.50 marks deducted per wrong answer",
    marksPerCorrect: 2.0,
    negativeMarkPerWrong: 0.5,
    isPatternVerified: true,
    patternSummary: "Tier I Objective Screening followed by Tier II modules.",
    subjects: ["Quantitative Aptitude", "General Intelligence", "English Comprehension", "General Awareness"],
    syllabus: { "Quantitative Aptitude": ["Trigonometry", "Geometry", "Data Interpretation"] },
    pyqCount: 1,
  },
  {
    id: "railway",
    name: "Railway",
    fullName: "RRB NTPC & Technical CBT Stages",
    group: "STATE_CENTRAL",
    difficulty: "MODERATE",
    durationLabel: "90 Mins",
    totalMarks: "100 / 120 Marks",
    negativeMarking: "1/3rd negative marking",
    marksPerCorrect: 1.0,
    negativeMarkPerWrong: 0.33,
    isPatternVerified: true,
    patternSummary: "CBT Stage 1 Screening, CBT Stage 2 Merit Exam, Skill Test.",
    subjects: ["Mathematics", "General Intelligence", "General Science", "Railway Awareness"],
    syllabus: { "General Science": ["Laws of Motion", "Optics", "Human Physiology"] },
    pyqCount: 1,
  },
  {
    id: "banking",
    name: "Banking",
    fullName: "IBPS PO / SBI PO & Clerk",
    group: "STATE_CENTRAL",
    difficulty: "HIGH",
    durationLabel: "60 Mins (Sectional 20m)",
    totalMarks: "100 Marks (Prelims)",
    negativeMarking: "0.25 marks per wrong answer",
    marksPerCorrect: 1.0,
    negativeMarkPerWrong: 0.25,
    isPatternVerified: true,
    patternSummary: "Prelims with 20-minute sectional timers, Mains + Interview.",
    subjects: ["Puzzles & Seating", "Data Interpretation", "Banking Awareness", "English Language"],
    syllabus: { "Banking Awareness": ["Repo & Reverse Repo", "Basel III Norms"] },
    pyqCount: 1,
  },
  {
    id: "neet",
    name: "NEET",
    fullName: "NEET UG National Medical Entrance",
    group: "TECHNICAL_MEDICAL",
    difficulty: "VERY_HIGH",
    durationLabel: "3 Hrs 20 Mins",
    totalMarks: "720 Marks (180 Qs)",
    negativeMarking: "+4 correct, -1 wrong",
    marksPerCorrect: 4.0,
    negativeMarkPerWrong: 1.0,
    isPatternVerified: true,
    patternSummary: "Single offline test covering NCERT Physics, Chemistry, Botany & Zoology.",
    subjects: ["Biology (Botany & Zoology)", "Organic Chemistry", "Physical Chemistry", "Mechanics & Optics"],
    syllabus: { Biology: ["Molecular Inheritance", "Plant Physiology"] },
    pyqCount: 1,
  },
  {
    id: "jee",
    name: "JEE",
    fullName: "JEE Main & Advanced Engineering",
    group: "TECHNICAL_MEDICAL",
    difficulty: "VERY_HIGH",
    durationLabel: "3 Hours",
    totalMarks: "300 Marks (Main)",
    negativeMarking: "+4 correct, -1 wrong",
    marksPerCorrect: 4.0,
    negativeMarkPerWrong: 1.0,
    isPatternVerified: true,
    patternSummary: "CBT with MCQ + Numerical Value questions across Physics, Chemistry & Mathematics.",
    subjects: ["Calculus & Algebra", "Coordinate Geometry", "Electromagnetism", "Thermodynamics"],
    syllabus: { Mathematics: ["Definite Integration", "Matrices"], Physics: ["Modern Physics", "Thermodynamics"] },
    pyqCount: 1,
  },
  {
    id: "defence",
    name: "Defence",
    fullName: "CDS, NDA & AFCAT Officer Entry",
    group: "CIVIL_SERVICES",
    difficulty: "HIGH",
    durationLabel: "2 Hours / Paper",
    totalMarks: "300 Marks (IMA/INA/AFA)",
    negativeMarking: "1/3rd negative marking",
    marksPerCorrect: 1.0,
    negativeMarkPerWrong: 0.33,
    isPatternVerified: true,
    patternSummary: "Written Objective Examination followed by 5-day SSB Interview.",
    subjects: ["Elementary Mathematics", "General Knowledge", "English Usage", "Military Affairs"],
    syllabus: { "General Knowledge": ["Indian Defence Exercises", "Constitutional Provisions"] },
    pyqCount: 1,
  },
  {
    id: "teaching",
    name: "Teaching Exams",
    fullName: "CTET, TNTET & UGC NET Eligibility",
    group: "STATE_CENTRAL",
    difficulty: "MODERATE",
    durationLabel: "2 Hrs 30 Mins",
    totalMarks: "150 Marks (150 Qs)",
    negativeMarking: "No negative marking",
    marksPerCorrect: 1.0,
    negativeMarkPerWrong: 0.0,
    isPatternVerified: true,
    patternSummary: "Paper I & Paper II assessing Child Pedagogy and Subject Competence.",
    subjects: ["Child Pedagogy", "Language I & II", "Environmental Studies", "Research Aptitude"],
    syllabus: { "Child Pedagogy": ["Piaget & Vygotsky", "Inclusive Education"] },
    pyqCount: 1,
  },
];

const SEED_PYQS = [
  {
    id: "q1",
    examId: "tnpsc",
    year: 2024,
    subject: "Indian Polity",
    topic: "Constitutional Amendments",
    subtopic: "Article 326",
    difficulty: "Medium",
    badge: "VERIFIED_PYQ",
    questionEn: "Which Constitutional Amendment Act lowered the voting age from 21 years to 18 years for Lok Sabha and State Assembly elections?",
    questionTa: "லோக்சபா மற்றும் மாநில சட்டமன்றத் தேர்தல்களில் வாக்களிக்கும் வயதை 21லிருந்து 18 ஆகக் குறைத்த அரசியலமைப்புத் திருத்தச் சட்டம் எது?",
    options: ["42nd Amendment Act, 1976", "44th Amendment Act, 1978", "61st Amendment Act, 1988", "73rd Amendment Act, 1992"],
    correctIndex: 2,
    explanation: "The 61st Constitutional Amendment Act of 1988 amended Article 326 of the Indian Constitution, reducing the voting age from 21 to 18 years.",
    frequencyCount: 7,
    source: "TNPSC Group I Prelims 2024",
  },
  {
    id: "q2",
    examId: "tnpsc",
    year: 2023,
    subject: "TN History & Culture",
    topic: "Thirukkural Ethics",
    subtopic: "Porutpal",
    difficulty: "Easy",
    badge: "VERIFIED_PYQ",
    questionEn: "In Thirukkural's Porutpal, which four pillars form the foundation of an ideal state according to Valluvar (Kural 381)?",
    questionTa: "திருக்குறளின் பொருட்பாலில் வள்ளுவர் (குறள் 381) குறிப்பிடும் சிறந்த அரசின் அடிப்படை அங்கங்கள் யாவை?",
    options: [
      "Army, Citizens, Treasury, Ministers, Allies, Fort",
      "Trade, Agriculture, Judiciary, Navy",
      "King, Poets, Merchants, Priests",
      "Taxation, Diplomacy, Guilds, Rivers",
    ],
    correctIndex: 0,
    explanation: "Kural 381 enumerates six essential elements of statecraft: Army, Citizens, Wealth/Resources, Ministers, Allies, and Fortifications.",
    frequencyCount: 9,
    source: "TNPSC Group II 2023",
  },
  {
    id: "q3",
    examId: "upsc",
    year: 2024,
    subject: "Indian Economy",
    topic: "Monetary Policy",
    subtopic: "SLR Ratio",
    difficulty: "Hard",
    badge: "VERIFIED_PYQ",
    questionEn: "When the Reserve Bank of India increases the Statutory Liquidity Ratio (SLR) during inflationary pressure, what is the immediate impact on commercial banks?",
    questionTa: "பணவீக்க அழுத்தத்தின்போது இந்திய ரிசர்வ் வங்கி SLR விகிதத்தை உயர்த்தினால் வணிக வங்கிகளின் கடன் வழங்கும் திறனில் என்ன மாற்றம் ஏற்படும்?",
    options: [
      "Lending capacity expands immediately",
      "Lendable liquidity decreases as more reserves stay in liquid assets",
      "Foreign exchange reserves automatically double",
      "Repo rate drops below zero",
    ],
    correctIndex: 1,
    explanation: "Higher SLR requires banks to keep more NDTL in approved liquid securities, shrinking lendable credit liquidity.",
    frequencyCount: 6,
    source: "UPSC CSE Prelims 2024",
  },
  {
    id: "q4",
    examId: "upsc",
    year: 2023,
    subject: "Environment & Ecology",
    topic: "Biodiversity & Ramsar",
    subtopic: "Tamil Nadu Wetlands",
    difficulty: "Medium",
    badge: "VERIFIED_PYQ",
    questionEn: "Which of the following wetlands in Tamil Nadu is known as the 'Point Calimere Wildlife and Bird Sanctuary' Ramsar site?",
    questionTa: "தமிழ்நாட்டில் உள்ள 'கோடியக்கரை வனவிலங்கு மற்றும் பறவைகள் சரணாலயம்' எந்த ராம்சர் ஈரநிலப் பகுதியில் அமைந்துள்ளது?",
    options: ["Nagapattinam Coast", "Nilgiri Biosphere", "Pulicat Lagoon North", "Gulf of Mannar Deep Reef"],
    correctIndex: 0,
    explanation: "Point Calimere sits along the Palk Strait coast in Nagapattinam/Mayiladuthurai district and was designated a Ramsar site in 2002.",
    frequencyCount: 5,
    source: "UPSC Prelims Practice Bank",
  },
  {
    id: "q5",
    examId: "ssc",
    year: 2024,
    subject: "Quantitative Aptitude",
    topic: "Time & Work",
    subtopic: "Combined Rate",
    difficulty: "Medium",
    badge: "VERIFIED_PYQ",
    questionEn: "A can finish a revision module in 12 days and B can finish the same module in 18 days. Working together, in how many days will they complete it?",
    questionTa: "A ஒரு பாடத்தை 12 நாட்களிலும் B அதே பாடத்தை 18 நாட்களிலும் முடிக்கிறார்கள் எனில் இருவரும் சேர்ந்து எத்தனை நாட்களில் முடிப்பார்கள்?",
    options: ["6.5 days", "7.2 days", "8.0 days", "9.5 days"],
    correctIndex: 1,
    explanation: "Combined rate = 1/12 + 1/18 = 5/36 per day. Total days = 36/5 = 7.2 days.",
    frequencyCount: 8,
    source: "SSC CGL Tier I 2024",
  },
  {
    id: "q6",
    examId: "tnpsc",
    year: 2025,
    subject: "General Science",
    topic: "Plant Physiology",
    subtopic: "Stomatal Regulation",
    difficulty: "Easy",
    badge: "AI_PRACTICE",
    questionEn: "Which plant hormone is primarily responsible for stomatal closure during drought stress to conserve water?",
    questionTa: "வறட்சி காலத்தில் நீரைச் சேமிக்க இலைத்துளைகளை மூடுவதற்குக் காரணமான தாவர ஹார்மோன் எது?",
    options: ["Auxin", "Gibberellin", "Abscisic Acid (ABA)", "Cytokinin"],
    correctIndex: 2,
    explanation: "Abscisic Acid (ABA) triggers potassium ion efflux from guard cells and closes stomata during water scarcity.",
    frequencyCount: 4,
    source: "EXAMNEX AI Practice Set",
  },
  {
    id: "q7",
    examId: "banking",
    year: 2024,
    subject: "Banking Awareness",
    topic: "RBI Instruments",
    subtopic: "SDF Corridor",
    difficulty: "Medium",
    badge: "VERIFIED_PYQ",
    questionEn: "What does the 'Standing Deposit Facility (SDF)' introduced by the RBI allow banks to do?",
    questionTa: "RBI அறிமுகப்படுத்திய 'Standing Deposit Facility (SDF)' வங்கிகளுக்கு எதைச் செய்ய அனுமதிக்கிறது?",
    options: [
      "Park excess liquidity with RBI without government security collateral",
      "Borrow long-term capital at zero interest",
      "Issue sovereign gold bonds directly",
      "Bypass KYC norms for corporate accounts",
    ],
    correctIndex: 0,
    explanation: "SDF enables the RBI to absorb surplus liquidity from banks overnight without providing G-Sec collateral.",
    frequencyCount: 5,
    source: "IBPS PO Mains 2024",
  },
  {
    id: "q8",
    examId: "neet",
    year: 2024,
    subject: "Biology",
    topic: "Molecular Inheritance",
    subtopic: "DNA Replication",
    difficulty: "Hard",
    badge: "VERIFIED_PYQ",
    questionEn: "During DNA replication in prokaryotes, which enzyme relieves the supercoiling tension ahead of the replication fork?",
    questionTa: "புரோகேரியோட்டுகளில் DNA இரட்டிப்பாதலின் போது ஏற்படும் சுருள் அழுத்தத்தைக் குறைக்கும் நொதி எது?",
    options: ["DNA Ligase", "DNA Gyrase (Topoisomerase II)", "RNA Primase", "Helicase"],
    correctIndex: 1,
    explanation: "DNA Gyrase relieves positive torsional strain created ahead of the unwinding replication fork.",
    frequencyCount: 6,
    source: "NEET UG 2024",
  },
  {
    id: "q9",
    examId: "railway",
    year: 2023,
    subject: "General Science",
    topic: "Optics",
    subtopic: "Mirrors",
    difficulty: "Easy",
    badge: "UNVERIFIED",
    questionEn: "Which mirror is used in vehicle headlights to produce a powerful parallel beam of light?",
    questionTa: "வாகனங்களின் முகப்பு விளக்குகளில் இணை ஒளிக்கற்றையை உருவாக்கப் பயன்படும் ஆடி எது?",
    options: ["Convex mirror", "Plane mirror", "Concave mirror", "Cylindrical mirror"],
    correctIndex: 2,
    explanation: "When a bulb filament is placed at the focus of a concave parabolic mirror, reflected rays emerge parallel.",
    frequencyCount: 4,
    source: "Community Contributed Draft",
  },
  {
    id: "q10",
    examId: "jee",
    year: 2024,
    subject: "Physics",
    topic: "Modern Physics",
    subtopic: "Photoelectric Effect",
    difficulty: "Medium",
    badge: "VERIFIED_PYQ",
    questionEn: "In the photoelectric effect, increasing the frequency of incident radiation above the threshold frequency directly increases:",
    questionTa: "ஒளிமின் விளைவில், படு கதிர்வீச்சின் அதிர்வெண்ணை அதிகரிக்கும்போது நேரடியாக அதிகரிப்பது எது?",
    options: [
      "Work function of the metal",
      "Maximum kinetic energy of emitted photoelectrons",
      "Threshold wavelength",
      "Mass of the electron",
    ],
    correctIndex: 1,
    explanation: "By Einstein's equation K_max = hν - φ₀, higher frequency linearly increases maximum kinetic energy.",
    frequencyCount: 7,
    source: "JEE Main Jan 2024",
  },
  {
    id: "q11",
    examId: "defence",
    year: 2024,
    subject: "Indian Polity",
    topic: "Parliament & President",
    subtopic: "Joint Sitting",
    difficulty: "Medium",
    badge: "VERIFIED_PYQ",
    questionEn: "Under which Article of the Constitution of India can the President summon a joint sitting of both Houses of Parliament?",
    questionTa: "இந்திய அரசியலமைப்பின் எந்தப் பிரிவின் கீழ் குடியரசுத் தலைவர் இரு அவைகளின் கூட்டு அமர்வைக் கூட்ட முடியும்?",
    options: ["Article 72", "Article 108", "Article 110", "Article 123"],
    correctIndex: 1,
    explanation: "Article 108 empowers the President to summon a joint sitting of Lok Sabha and Rajya Sabha to resolve a deadlock.",
    frequencyCount: 6,
    source: "CDS I 2024",
  },
  {
    id: "q12",
    examId: "teaching",
    year: 2024,
    subject: "Child Pedagogy",
    topic: "Constructivism",
    subtopic: "ZPD",
    difficulty: "Easy",
    badge: "AI_PRACTICE",
    questionEn: "Lev Vygotsky's 'Zone of Proximal Development (ZPD)' primarily emphasizes which instructional practice?",
    questionTa: "லெவ் வைகாட்ஸ்கியின் 'அண்மை வளர்ச்சி மண்டலம் (ZPD)' எந்தக் கற்பித்தல் முறையை வலியுறுத்துகிறது?",
    options: [
      "Rote memorization without peer interaction",
      "Scaffolded guidance by a more knowledgeable teacher or peer",
      "Strict standardized testing every week",
      "Passive lecture-only instruction",
    ],
    correctIndex: 1,
    explanation: "ZPD represents learning achieved through structured scaffolding from a skilled mentor or peer.",
    frequencyCount: 5,
    source: "EXAMNEX AI Practice Set",
  },
].map((item) => ({
  ...item,
  contentHash: computePyqContentHash(item.examId, item.questionEn),
}));

/**
 * Storage abstraction supporting PostgreSQL (via `pg.Pool` when DATABASE_URL is configured)
 * and a strict schema-faithful in-memory store for isolated unit/API testing.
 */
export class ExamnexDatabase {
  constructor(pgPool = null) {
    this.pool = pgPool;
    this.users = new Map();
    this.revokedTokens = new Set();
    this.resetTokens = new Map();
    this.emailVerificationTokens = new Map();
    this.progress = new Map();
    this.sessions = new Map();
    this.answers = new Map();
    this.mistakes = new Map();
    this.revisions = new Map();
    this.achievements = new Map();
    this.aiMessages = new Map();
    this.pyqImports = [];
    this.exams = SEED_EXAMS.map((e) => ({ ...e }));
    this.pyqs = SEED_PYQS.map((q) => ({ ...q }));
  }

  static async createFromEnv() {
    if (process.env.DATABASE_URL) {
      try {
        const { default: pg } = await import("pg");
        const pool = new pg.Pool({ connectionString: process.env.DATABASE_URL });
        await pool.query("SELECT 1");
        return new ExamnexDatabase(pool);
      } catch (err) {
        console.warn("PostgreSQL connection unavailable, falling back to test store:", err.message);
      }
    }
    return new ExamnexDatabase(null);
  }

  // --- Users & Auth ---
  async findUserByEmail(email) {
    const normalized = email.trim().toLowerCase();
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM users WHERE email = $1", [normalized]);
      return r.rows[0] ? this.#mapPgUser(r.rows[0]) : null;
    }
    for (const u of this.users.values()) {
      if (u.email === normalized) return u;
    }
    return null;
  }

  async findUserByGoogleSub(googleSub) {
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM users WHERE google_sub = $1", [googleSub]);
      return r.rows[0] ? this.#mapPgUser(r.rows[0]) : null;
    }
    for (const u of this.users.values()) {
      if (u.googleSub === googleSub) return u;
    }
    return null;
  }

  async findUserById(userId) {
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM users WHERE id = $1", [userId]);
      return r.rows[0] ? this.#mapPgUser(r.rows[0]) : null;
    }
    return this.users.get(userId) || null;
  }

  async createUser({ name, email, passwordHash = null, googleSub = null, photoUrl = null, emailVerified = false }) {
    const id = crypto.randomUUID();
    const normalizedEmail = email.trim().toLowerCase();
    const now = new Date().toISOString();
    if (this.pool) {
      const r = await this.pool.query(
        `INSERT INTO users (id, name, email, password_hash, email_verified, google_sub, profile_image)
         VALUES ($1, $2, $3, $4, $5, $6, $7)
         RETURNING *`,
        [id, name.trim(), normalizedEmail, passwordHash, Boolean(emailVerified), googleSub, photoUrl]
      );
      return this.#mapPgUser(r.rows[0]);
    }
    const user = {
      id,
      name: name.trim(),
      email: normalizedEmail,
      passwordHash,
      emailVerified: Boolean(emailVerified),
      googleSub,
      photoUrl,
      preferredLanguage: "ENGLISH",
      targetExamId: "tnpsc",
      dailyQuestionGoal: 30,
      dailyMinutesGoal: 90,
      studyBio: "",
      streakDays: 0,
      xpPoints: 0,
      createdAt: now,
      updatedAt: now,
    };
    this.users.set(id, user);
    return user;
  }

  async linkGoogleSub(userId, googleSub, photoUrl) {
    if (this.pool) {
      const r = await this.pool.query(
        `UPDATE users SET google_sub = $2, email_verified = TRUE, profile_image = COALESCE($3, profile_image), updated_at = NOW()
         WHERE id = $1 RETURNING *`,
        [userId, googleSub, photoUrl]
      );
      return this.#mapPgUser(r.rows[0]);
    }
    const user = this.users.get(userId);
    if (!user) return null;
    user.googleSub = googleSub;
    user.emailVerified = true;
    if (photoUrl) user.photoUrl = photoUrl;
    user.updatedAt = new Date().toISOString();
    return user;
  }

  async createEmailVerificationToken(userId, tokenHash) {
    const expiresAt = new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString();
    if (this.pool) {
      await this.pool.query(
        "INSERT INTO email_verification_tokens (user_id, token_hash, expires_at) VALUES ($1, $2, $3)",
        [userId, tokenHash, expiresAt]
      );
      return;
    }
    this.emailVerificationTokens.set(tokenHash, { userId, expiresAt, verifiedAt: null });
  }

  async consumeEmailVerificationToken(tokenHash) {
    if (this.pool) {
      const res = await this.pool.query(
        `SELECT * FROM email_verification_tokens
         WHERE token_hash = $1 AND verified_at IS NULL AND expires_at > NOW()
         LIMIT 1`,
        [tokenHash]
      );
      if (!res.rows[0]) return null;
      const row = res.rows[0];
      await this.pool.query("UPDATE email_verification_tokens SET verified_at = NOW() WHERE id = $1", [row.id]);
      const updated = await this.pool.query(
        "UPDATE users SET email_verified = TRUE, updated_at = NOW() WHERE id = $1 RETURNING *",
        [row.user_id]
      );
      return updated.rows[0] ? this.#mapPgUser(updated.rows[0]) : null;
    }
    const rec = this.emailVerificationTokens.get(tokenHash);
    if (!rec || rec.verifiedAt || new Date(rec.expiresAt).getTime() <= Date.now()) return null;
    const user = this.users.get(rec.userId);
    if (!user) return null;
    user.emailVerified = true;
    user.updatedAt = new Date().toISOString();
    rec.verifiedAt = new Date().toISOString();
    return user;
  }

  async updateProfile(userId, patch) {
    if (this.pool) {
      const r = await this.pool.query(
        `UPDATE users SET
           name = COALESCE($2, name),
           preferred_language = COALESCE($3, preferred_language),
           target_exam_id = COALESCE($4, target_exam_id),
           daily_study_goal_questions = COALESCE($5, daily_study_goal_questions),
           daily_study_goal_minutes = COALESCE($6, daily_study_goal_minutes),
           study_bio = COALESCE($7, study_bio),
           updated_at = NOW()
         WHERE id = $1 RETURNING *`,
        [
          userId,
          patch.name ?? null,
          patch.preferredLanguage ?? null,
          patch.targetExamId ?? null,
          patch.dailyQuestionGoal ?? null,
          patch.dailyMinutesGoal ?? null,
          patch.studyBio ?? null,
        ]
      );
      return r.rows[0] ? this.#mapPgUser(r.rows[0]) : null;
    }
    const user = this.users.get(userId);
    if (!user) return null;
    if (patch.name !== undefined) user.name = patch.name;
    if (patch.preferredLanguage !== undefined) user.preferredLanguage = patch.preferredLanguage;
    if (patch.targetExamId !== undefined) user.targetExamId = patch.targetExamId;
    if (patch.dailyQuestionGoal !== undefined) user.dailyQuestionGoal = patch.dailyQuestionGoal;
    if (patch.dailyMinutesGoal !== undefined) user.dailyMinutesGoal = patch.dailyMinutesGoal;
    if (patch.studyBio !== undefined) user.studyBio = patch.studyBio;
    user.updatedAt = new Date().toISOString();
    return user;
  }

  async createPasswordResetToken(userId, tokenHash) {
    const expiresAt = new Date(Date.now() + 15 * 60 * 1000).toISOString();
    if (this.pool) {
      await this.pool.query(
        "INSERT INTO password_reset_tokens (user_id, token_hash, expires_at) VALUES ($1, $2, $3)",
        [userId, tokenHash, expiresAt]
      );
      return;
    }
    this.resetTokens.set(tokenHash, { userId, expiresAt, usedAt: null });
  }

  async consumePasswordResetToken(tokenHash, newPasswordHash) {
    if (this.pool) {
      const res = await this.pool.query(
        `SELECT * FROM password_reset_tokens
         WHERE token_hash = $1 AND used_at IS NULL AND expires_at > NOW()
         LIMIT 1`,
        [tokenHash]
      );
      if (!res.rows[0]) return false;
      const row = res.rows[0];
      await this.pool.query("UPDATE users SET password_hash = $2, updated_at = NOW() WHERE id = $1", [
        row.user_id,
        newPasswordHash,
      ]);
      await this.pool.query("UPDATE password_reset_tokens SET used_at = NOW() WHERE id = $1", [row.id]);
      return true;
    }
    const rec = this.resetTokens.get(tokenHash);
    if (!rec || rec.usedAt || new Date(rec.expiresAt).getTime() <= Date.now()) return false;
    const user = this.users.get(rec.userId);
    if (!user) return false;
    user.passwordHash = newPasswordHash;
    rec.usedAt = new Date().toISOString();
    return true;
  }

  async revokeToken(jti, expSec) {
    if (this.pool) {
      await this.pool.query(
        "INSERT INTO revoked_tokens (jti, expires_at) VALUES ($1, to_timestamp($2)) ON CONFLICT DO NOTHING",
        [jti, expSec]
      );
      return;
    }
    this.revokedTokens.add(jti);
  }

  async isTokenRevoked(jti) {
    if (this.pool) {
      const r = await this.pool.query("SELECT 1 FROM revoked_tokens WHERE jti = $1", [jti]);
      return r.rowCount > 0;
    }
    return this.revokedTokens.has(jti);
  }

  // --- Exams & PYQs ---
  async getExams() {
    if (this.pool) {
      const r = await this.pool.query(
        `SELECT e.*, COALESCE(q.cnt, 0)::int AS real_pyq_count
         FROM exam_tracks e
         LEFT JOIN (SELECT exam_id, COUNT(*) AS cnt FROM pyq_papers GROUP BY exam_id) q ON q.exam_id = e.id
         ORDER BY e.name ASC`
      );
      if (r.rows.length > 0) return r.rows.map((row) => this.#mapPgExam(row));
    }
    return this.exams.map((exam) => ({
      ...exam,
      pyqCount: this.pyqs.filter((q) => q.examId === exam.id).length,
    }));
  }

  async getExamById(examId) {
    if (this.pool) {
      const r = await this.pool.query(
        `SELECT e.*, COALESCE(q.cnt, 0)::int AS real_pyq_count
         FROM exam_tracks e
         LEFT JOIN (SELECT exam_id, COUNT(*) AS cnt FROM pyq_papers GROUP BY exam_id) q ON q.exam_id = e.id
         WHERE e.id = $1`,
        [examId]
      );
      if (r.rows[0]) return this.#mapPgExam(r.rows[0]);
    }
    const exam = this.exams.find((e) => e.id === examId);
    if (!exam) return null;
    return {
      ...exam,
      pyqCount: this.pyqs.filter((q) => q.examId === exam.id).length,
    };
  }

  async queryPyqs({ examId, year, subject, topic, difficulty, badge, q }) {
    if (this.pool) {
      const clauses = [];
      const params = [];
      if (examId) { params.push(examId); clauses.push(`exam_id = $${params.length}`); }
      if (year) { params.push(Number(year)); clauses.push(`year = $${params.length}`); }
      if (subject) { params.push(subject); clauses.push(`subject = $${params.length}`); }
      if (topic) { params.push(topic); clauses.push(`topic = $${params.length}`); }
      if (difficulty) { params.push(difficulty); clauses.push(`difficulty = $${params.length}`); }
      if (badge) { params.push(badge); clauses.push(`verification_status = $${params.length}`); }
      if (q) {
        params.push(`%${q}%`);
        clauses.push(`(question_en ILIKE $${params.length} OR topic ILIKE $${params.length} OR subject ILIKE $${params.length})`);
      }
      const whereSql = clauses.length ? `WHERE ${clauses.join(" AND ")}` : "";
      const r = await this.pool.query(`SELECT * FROM pyq_papers ${whereSql} ORDER BY year DESC, created_at DESC`, params);
      return r.rows.map((row) => this.#mapPgPyq(row));
    }
    return this.pyqs.filter((item) => {
      if (examId && item.examId !== examId) return false;
      if (year && String(item.year) !== String(year)) return false;
      if (subject && item.subject !== subject) return false;
      if (topic && item.topic !== topic) return false;
      if (difficulty && item.difficulty !== difficulty) return false;
      if (badge && item.badge !== badge) return false;
      if (q) {
        const needle = q.toLowerCase();
        if (
          !item.questionEn.toLowerCase().includes(needle) &&
          !item.topic.toLowerCase().includes(needle) &&
          !item.subject.toLowerCase().includes(needle)
        ) {
          return false;
        }
      }
      return true;
    });
  }

  async getPyqById(questionId) {
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM pyq_papers WHERE id = $1", [questionId]);
      return r.rows[0] ? this.#mapPgPyq(r.rows[0]) : null;
    }
    return this.pyqs.find((p) => p.id === questionId) || null;
  }

  async importPyqQuestions(studentId, { examId = "tnpsc", fileName, mimeType = "text/plain", extractionMethod, questions }) {
    const validBadges = new Set(["VERIFIED_PYQ", "AI_PRACTICE", "UNVERIFIED"]);
    const inserted = [];
    let duplicateCount = 0;
    let skippedCount = 0;

    for (const raw of questions) {
      const stem = typeof raw.questionEn === "string" ? raw.questionEn.trim() : "";
      const options = Array.isArray(raw.options) ? raw.options.map((o) => String(o).trim()).filter(Boolean) : [];
      const correctIndex = Number.isInteger(raw.correctIndex) ? raw.correctIndex : 0;
      if (stem.length < 10 || options.length < 2 || correctIndex < 0 || correctIndex >= options.length) {
        skippedCount += 1;
        continue;
      }
      const targetExamId = typeof raw.examId === "string" && this.exams.some((e) => e.id === raw.examId)
        ? raw.examId
        : examId;
      const contentHash = computePyqContentHash(targetExamId, stem);
      const rawBadge = raw.badge || raw.verificationStatus;
      const badge = validBadges.has(rawBadge) ? rawBadge : "UNVERIFIED";
      const year = Number.isInteger(raw.year) && raw.year >= 1980 && raw.year <= 2030 ? raw.year : new Date().getFullYear();
      const subject = typeof raw.subject === "string" && raw.subject.trim() ? raw.subject.trim().slice(0, 100) : "General Studies";
      const topic = typeof raw.topic === "string" && raw.topic.trim() ? raw.topic.trim().slice(0, 120) : "Imported Topic";
      const subtopic = typeof raw.subtopic === "string" ? raw.subtopic.trim().slice(0, 120) : "";
      const difficulty = ["Easy", "Medium", "Hard"].includes(raw.difficulty) ? raw.difficulty : "Medium";
      const questionTa = typeof raw.questionTa === "string" && raw.questionTa.trim() ? raw.questionTa.trim() : stem;
      const explanation = typeof raw.explanation === "string" && raw.explanation.trim()
        ? raw.explanation.trim()
        : "Imported from question paper.";
      const rawSource = raw.source || raw.sourcePaper;
      const source = typeof rawSource === "string" && rawSource.trim() ? rawSource.trim().slice(0, 160) : fileName.slice(0, 160);
      const id = `imp_${crypto.randomUUID().replace(/-/g, "").slice(0, 16)}`;

      if (this.pool) {
        const dup = await this.pool.query("SELECT id FROM pyq_papers WHERE content_hash = $1 LIMIT 1", [contentHash]);
        if (dup.rowCount > 0) {
          duplicateCount += 1;
          continue;
        }
        const r = await this.pool.query(
          `INSERT INTO pyq_papers (id, exam_id, year, subject, topic, subtopic, difficulty, verification_status, question_en, question_ta, options, correct_index, explanation, frequency_count, source, content_hash, created_by_user_id)
           VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11::jsonb, $12, $13, 1, $14, $15, $16)
           ON CONFLICT (content_hash) DO NOTHING
           RETURNING *`,
          [id, targetExamId, year, subject, topic, subtopic, difficulty, badge, stem, questionTa, JSON.stringify(options), correctIndex, explanation, source, contentHash, studentId]
        );
        if (r.rowCount === 0) {
          duplicateCount += 1;
        } else {
          inserted.push(this.#mapPgPyq(r.rows[0]));
        }
      } else {
        if (this.pyqs.some((existing) => existing.contentHash === contentHash)) {
          duplicateCount += 1;
          continue;
        }
        const created = {
          id,
          examId: targetExamId,
          year,
          subject,
          topic,
          subtopic,
          difficulty,
          badge,
          verificationStatus: badge,
          questionEn: stem,
          questionTa,
          options,
          correctIndex,
          explanation,
          frequencyCount: 1,
          source,
          contentHash,
          createdByUserId: studentId,
        };
        this.pyqs.unshift(created);
        inserted.push(created);
      }
    }

    if (this.pool) {
      await this.pool.query(
        `INSERT INTO pyq_imports (student_id, exam_id, file_name, mime_type, extraction_method, imported_count, duplicate_count, skipped_count)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8)`,
        [studentId, examId, fileName.slice(0, 200), mimeType.slice(0, 100), extractionMethod.slice(0, 64), inserted.length, duplicateCount, skippedCount]
      );
    } else {
      this.pyqImports.push({
        id: crypto.randomUUID(),
        studentId,
        examId,
        fileName,
        mimeType,
        extractionMethod,
        importedCount: inserted.length,
        duplicateCount,
        skippedCount,
        createdAt: new Date().toISOString(),
      });
    }

    return {
      importedCount: inserted.length,
      duplicateCount,
      skippedCount,
      importedQuestions: inserted,
      questions: inserted,
    };
  }

  async verifyPyqQuestion(questionId, badge, studentId) {
    if (!["VERIFIED_PYQ", "AI_PRACTICE", "UNVERIFIED"].includes(badge)) {
      return { status: 400 };
    }
    if (this.pool) {
      const check = await this.pool.query("SELECT id, created_by_user_id FROM pyq_papers WHERE id = $1", [questionId]);
      if (!check.rows[0]) return { status: 404 };
      if (!studentId || check.rows[0].created_by_user_id !== studentId) return { status: 403 };
      const r = await this.pool.query(
        "UPDATE pyq_papers SET verification_status = $2 WHERE id = $1 AND created_by_user_id = $3 RETURNING *",
        [questionId, badge, studentId]
      );
      if (!r.rows[0]) return { status: 404 };
      return { status: 200, question: this.#mapPgPyq(r.rows[0]) };
    }
    const q = this.pyqs.find((item) => item.id === questionId);
    if (!q) return { status: 404 };
    if (!studentId || q.createdByUserId !== studentId) return { status: 403 };
    q.badge = badge;
    q.verificationStatus = badge;
    return { status: 200, question: q };
  }

  async getPyqTrends(examId = null) {
    const questions = await this.queryPyqs({ examId: examId || undefined });
    const grouped = new Map();
    for (const q of questions) {
      const key = `${q.topic}::${q.subject}`;
      const cur = grouped.get(key) || {
        topic: q.topic,
        subject: q.subject,
        questionCount: 0,
        verifiedCount: 0,
        appearances: 0,
      };
      cur.questionCount += 1;
      if (q.badge === "VERIFIED_PYQ") cur.verifiedCount += 1;
      cur.appearances += Number(q.frequencyCount || 1);
      grouped.set(key, cur);
    }
    const total = Math.max(1, questions.length);
    const trends = [...grouped.values()]
      .sort((a, b) => b.appearances - a.appearances)
      .slice(0, 8)
      .map((item) => ({
        topic: item.topic,
        subject: item.subject,
        appearances: item.appearances,
        questionCount: item.questionCount,
        verifiedCount: item.verifiedCount,
        trendDelta: `${Math.round((item.questionCount / total) * 100)}% of bank`,
      }));
    return {
      totalQuestions: questions.length,
      verifiedCount: questions.filter((q) => q.badge === "VERIFIED_PYQ").length,
      trends,
    };
  }

  // --- AI Teacher Messages ---
  async listAiMessages(studentId) {
    if (this.pool) {
      const r = await this.pool.query(
        "SELECT * FROM ai_messages WHERE student_id = $1 ORDER BY created_at ASC LIMIT 200",
        [studentId]
      );
      return r.rows.map((row) => this.#mapPgAiMessage(row));
    }
    return (this.aiMessages.get(studentId) || []).slice(-200);
  }

  async saveAiMessage(
    studentId,
    {
      role,
      content,
      tag = null,
      examId = "tnpsc",
      language = "ENGLISH",
      isError = false,
      citations = [],
      searchQueries = [],
      webSearchUsed = false,
    }
  ) {
    const id = crypto.randomUUID();
    const createdAt = new Date().toISOString();
    const safeCitations = Array.isArray(citations) ? citations.slice(0, 6) : [];
    const safeQueries = Array.isArray(searchQueries) ? searchQueries.slice(0, 5) : [];
    if (this.pool) {
      const r = await this.pool.query(
        `INSERT INTO ai_messages (id, student_id, role, content, tag, exam_id, language, is_error, citations, search_queries, web_search_used)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9::jsonb, $10::jsonb, $11) RETURNING *`,
        [id, studentId, role, content, tag, examId, language, Boolean(isError), JSON.stringify(safeCitations), JSON.stringify(safeQueries), Boolean(webSearchUsed)]
      );
      return this.#mapPgAiMessage(r.rows[0]);
    }
    const list = this.aiMessages.get(studentId) || [];
    const msg = {
      id,
      studentId,
      role,
      content,
      text: content,
      tag,
      examId,
      language,
      isError: Boolean(isError),
      citations: safeCitations,
      searchQueries: safeQueries,
      webSearchUsed: Boolean(webSearchUsed),
      createdAt,
    };
    list.push(msg);
    this.aiMessages.set(studentId, list);
    return msg;
  }

  async clearAiMessages(studentId) {
    if (this.pool) {
      await this.pool.query("DELETE FROM ai_messages WHERE student_id = $1", [studentId]);
      return;
    }
    this.aiMessages.delete(studentId);
  }

  // --- Student Progress ---
  async getStudentProgress(studentId) {
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM student_progress WHERE student_id = $1 ORDER BY subject ASC", [studentId]);
      return r.rows.map((row) => this.#mapPgProgress(row));
    }
    return [...this.progress.values()].filter((p) => p.studentId === studentId);
  }

  async upsertTopicProgress(studentId, { examId, subject, completedTopicsDelta = 0, questionsDelta = 0, correctDelta = 0, studyTimeDelta = 0 }) {
    if (this.pool) {
      const r = await this.pool.query(
        `INSERT INTO student_progress (student_id, exam_id, subject, completed_topics, questions_practiced, correct_count, study_time_seconds, mastery_percentage)
         VALUES ($1, $2, $3, $4, $5, $6, $7, CASE WHEN $5 > 0 THEN LEAST(100, ROUND(($6::numeric / $5) * 100)) ELSE 0 END)
         ON CONFLICT (student_id, exam_id, subject)
         DO UPDATE SET
           completed_topics = student_progress.completed_topics + $4,
           questions_practiced = student_progress.questions_practiced + $5,
           correct_count = student_progress.correct_count + $6,
           study_time_seconds = student_progress.study_time_seconds + $7,
           mastery_percentage = CASE WHEN (student_progress.questions_practiced + $5) > 0
             THEN LEAST(100, ROUND(((student_progress.correct_count + $6)::numeric / (student_progress.questions_practiced + $5)) * 100))
             ELSE 0 END,
           updated_at = NOW()
         RETURNING *`,
        [studentId, examId, subject, completedTopicsDelta, questionsDelta, correctDelta, studyTimeDelta]
      );
      return this.#mapPgProgress(r.rows[0]);
    }
    const key = `${studentId}:${examId}:${subject}`;
    const existing = this.progress.get(key) || {
      id: crypto.randomUUID(),
      studentId,
      examId,
      subject,
      completedTopics: 0,
      masteryPercentage: 0,
      questionsPracticed: 0,
      correctCount: 0,
      studyTimeSeconds: 0,
      updatedAt: new Date().toISOString(),
    };
    existing.completedTopics += completedTopicsDelta;
    existing.questionsPracticed += questionsDelta;
    existing.correctCount += correctDelta;
    existing.studyTimeSeconds += studyTimeDelta;
    existing.masteryPercentage = existing.questionsPracticed > 0
      ? Math.min(100, Math.round((existing.correctCount / existing.questionsPracticed) * 100))
      : 0;
    existing.updatedAt = new Date().toISOString();
    this.progress.set(key, existing);
    return existing;
  }

  // --- Test Sessions & Answers ---
  async createTestSession(studentId, { examId, testType, title, questionIds, durationSeconds }) {
    const id = crypto.randomUUID();
    const now = new Date().toISOString();
    if (this.pool) {
      const r = await this.pool.query(
        `INSERT INTO test_sessions (id, student_id, exam_id, test_type, title, question_ids, duration_seconds, remaining_seconds)
         VALUES ($1, $2, $3, $4, $5, $6::jsonb, $7, $7) RETURNING *`,
        [id, studentId, examId, testType, title, JSON.stringify(questionIds), durationSeconds]
      );
      return this.#mapPgSession(r.rows[0]);
    }
    const session = {
      id,
      studentId,
      examId,
      testType,
      title,
      questionIds,
      durationSeconds,
      remainingSeconds: durationSeconds,
      startTime: now,
      completionTime: null,
      score: 0,
      netScoreX100: 0,
      penaltyDeductedX100: 0,
      patternVerified: false,
      accuracy: 0,
      status: "IN_PROGRESS",
    };
    this.sessions.set(id, session);
    return session;
  }

  async getTestSessionOwned(sessionId, studentId) {
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM test_sessions WHERE id = $1", [sessionId]);
      if (!r.rows[0]) return { status: 404, session: null };
      if (r.rows[0].student_id !== studentId) return { status: 403, session: null };
      return { status: 200, session: this.#mapPgSession(r.rows[0]) };
    }
    const s = this.sessions.get(sessionId);
    if (!s) return { status: 404, session: null };
    if (s.studentId !== studentId) return { status: 403, session: null };
    return { status: 200, session: s };
  }

  async listResumableSessions(studentId) {
    if (this.pool) {
      const r = await this.pool.query(
        "SELECT * FROM test_sessions WHERE student_id = $1 AND status = 'IN_PROGRESS' ORDER BY start_time DESC",
        [studentId]
      );
      return r.rows.map((row) => this.#mapPgSession(row));
    }
    return [...this.sessions.values()].filter((s) => s.studentId === studentId && s.status === "IN_PROGRESS");
  }

  async listCompletedSessions(studentId) {
    if (this.pool) {
      const r = await this.pool.query(
        "SELECT * FROM test_sessions WHERE student_id = $1 AND status = 'COMPLETED' ORDER BY completion_time DESC",
        [studentId]
      );
      return r.rows.map((row) => this.#mapPgSession(row));
    }
    return [...this.sessions.values()].filter((s) => s.studentId === studentId && s.status === "COMPLETED");
  }

  async saveTestAnswer(studentId, sessionId, { questionId, selectedAnswer, correctAnswer, markedForReview = false, timeSpentSeconds = 0 }) {
    const isCorrect = selectedAnswer !== null && selectedAnswer !== undefined && selectedAnswer === correctAnswer;
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO test_answers (session_id, student_id, question_id, selected_answer, correct_answer, is_correct, marked_for_review, time_spent_seconds)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
         ON CONFLICT (session_id, question_id)
         DO UPDATE SET
           selected_answer = EXCLUDED.selected_answer,
           is_correct = EXCLUDED.is_correct,
           marked_for_review = EXCLUDED.marked_for_review,
           time_spent_seconds = EXCLUDED.time_spent_seconds,
           answered_at = NOW()`,
        [sessionId, studentId, questionId, selectedAnswer ?? null, correctAnswer, isCorrect, markedForReview, timeSpentSeconds]
      );
      return;
    }
    const key = `${sessionId}:${questionId}`;
    this.answers.set(key, {
      id: crypto.randomUUID(),
      sessionId,
      studentId,
      questionId,
      selectedAnswer: selectedAnswer ?? null,
      correctAnswer,
      isCorrect,
      markedForReview,
      timeSpentSeconds,
      answeredAt: new Date().toISOString(),
    });
  }

  async getSessionAnswers(sessionId, studentId) {
    if (this.pool) {
      const r = await this.pool.query(
        "SELECT * FROM test_answers WHERE session_id = $1 AND student_id = $2",
        [sessionId, studentId]
      );
      return r.rows;
    }
    return [...this.answers.values()].filter((a) => a.sessionId === sessionId && a.studentId === studentId);
  }

  async submitTestSession(studentId, sessionId, remainingSeconds = 0) {
    const owned = await this.getTestSessionOwned(sessionId, studentId);
    if (owned.status !== 200) return owned;
    const session = owned.session;
    if (session.status === "COMPLETED") {
      return { status: 409, session, error: "Test session already completed" };
    }

    const ansList = await this.getSessionAnswers(sessionId, studentId);
    const total = Math.max(1, session.questionIds.length);
    const correctCount = ansList.filter((a) => a.isCorrect ?? a.is_correct).length;
    const wrongCount = ansList.filter((a) => {
      const sel = a.selectedAnswer ?? a.selected_answer;
      const cor = a.isCorrect ?? a.is_correct;
      return sel !== null && sel !== undefined && !cor;
    }).length;

    const exam = await this.getExamById(session.examId);
    const patternVerified = Boolean(exam && exam.isPatternVerified);
    const marksPerCorrect = patternVerified ? Number(exam.marksPerCorrect || 1) : 1;
    const negativePerWrong = patternVerified ? Number(exam.negativeMarkPerWrong || 0) : 0;

    const penaltyDeductedX100 = Math.round(wrongCount * negativePerWrong * 100);
    const netScoreX100 = Math.round((correctCount * marksPerCorrect - wrongCount * negativePerWrong) * 100);
    const accuracy = Math.round((correctCount / total) * 100);
    const score = Math.max(0, Math.round(netScoreX100 / 100));
    const xpDelta = correctCount * 10 + 20;

    if (this.pool) {
      const r = await this.pool.query(
        `UPDATE test_sessions
         SET status = 'COMPLETED', completion_time = NOW(), score = $2, net_score_x100 = $3, penalty_deducted_x100 = $4, pattern_verified = $5, accuracy = $6, remaining_seconds = $7
         WHERE id = $1 AND student_id = $8 RETURNING *`,
        [sessionId, score, netScoreX100, penaltyDeductedX100, patternVerified, accuracy, remainingSeconds, studentId]
      );
      await this.pool.query(
        `UPDATE users SET xp_points = xp_points + $2, streak_days = GREATEST(streak_days, 1), updated_at = NOW() WHERE id = $1`,
        [studentId, xpDelta]
      );
      return { status: 200, session: this.#mapPgSession(r.rows[0]), correctCount, wrongCount, total };
    }

    session.status = "COMPLETED";
    session.completionTime = new Date().toISOString();
    session.score = score;
    session.netScoreX100 = netScoreX100;
    session.penaltyDeductedX100 = penaltyDeductedX100;
    session.patternVerified = patternVerified;
    session.accuracy = accuracy;
    session.remainingSeconds = remainingSeconds;
    const user = this.users.get(studentId);
    if (user) {
      user.xpPoints += xpDelta;
      user.streakDays = Math.max(user.streakDays, 1);
    }
    return { status: 200, session, correctCount, wrongCount, total };
  }

  // --- Mistakes ---
  async getMistakes(studentId) {
    if (this.pool) {
      const r = await this.pool.query(
        "SELECT * FROM mistake_book WHERE student_id = $1 ORDER BY last_incorrect_attempt DESC",
        [studentId]
      );
      return r.rows.map((row) => this.#mapPgMistake(row));
    }
    return [...this.mistakes.values()].filter((m) => m.studentId === studentId);
  }

  async saveMistake(studentId, { questionId, lastWrongIndex, mistakeReason = "" }) {
    if (this.pool) {
      const r = await this.pool.query(
        `INSERT INTO mistake_book (student_id, question_id, last_wrong_index, mistake_reason, mastery_status)
         VALUES ($1, $2, $3, $4, 'ACTIVE')
         ON CONFLICT (student_id, question_id)
         DO UPDATE SET
           last_wrong_index = EXCLUDED.last_wrong_index,
           mistake_count = mistake_book.mistake_count + 1,
           mistake_reason = EXCLUDED.mistake_reason,
           last_incorrect_attempt = NOW(),
           mastery_status = 'ACTIVE'
         RETURNING *`,
        [studentId, questionId, lastWrongIndex, mistakeReason]
      );
      return this.#mapPgMistake(r.rows[0]);
    }
    const key = `${studentId}:${questionId}`;
    const existing = this.mistakes.get(key);
    if (existing) {
      existing.lastWrongIndex = lastWrongIndex;
      existing.mistakeCount += 1;
      existing.mistakeReason = mistakeReason || existing.mistakeReason;
      existing.lastIncorrectAttempt = new Date().toISOString();
      existing.masteryStatus = "ACTIVE";
      return existing;
    }
    const created = {
      id: crypto.randomUUID(),
      studentId,
      questionId,
      lastWrongIndex,
      mistakeCount: 1,
      mistakeReason,
      lastIncorrectAttempt: new Date().toISOString(),
      masteryStatus: "ACTIVE",
    };
    this.mistakes.set(key, created);
    return created;
  }

  async retryMistake(studentId, mistakeId, selectedAnswer) {
    let entry = null;
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM mistake_book WHERE id = $1", [mistakeId]);
      if (!r.rows[0]) return { status: 404 };
      if (r.rows[0].student_id !== studentId) return { status: 403 };
      entry = r.rows[0];
    } else {
      entry = [...this.mistakes.values()].find((m) => m.id === mistakeId) || null;
      if (!entry) return { status: 404 };
      if (entry.studentId !== studentId) return { status: 403 };
    }

    const qId = entry.questionId || entry.question_id;
    const question = await this.getPyqById(qId);
    if (!question) return { status: 404 };
    const isCorrect = selectedAnswer === question.correctIndex;

    if (this.pool) {
      const r = await this.pool.query(
        isCorrect
          ? "UPDATE mistake_book SET mastery_status = 'RESOLVED' WHERE id = $1 RETURNING *"
          : "UPDATE mistake_book SET last_wrong_index = $2, mistake_count = mistake_count + 1, last_incorrect_attempt = NOW(), mastery_status = 'ACTIVE' WHERE id = $1 RETURNING *",
        isCorrect ? [mistakeId] : [mistakeId, selectedAnswer]
      );
      return { status: 200, isCorrect, resolved: isCorrect, mistake: this.#mapPgMistake(r.rows[0]) };
    }

    if (isCorrect) {
      entry.masteryStatus = "RESOLVED";
    } else {
      entry.lastWrongIndex = selectedAnswer;
      entry.mistakeCount += 1;
      entry.lastIncorrectAttempt = new Date().toISOString();
      entry.masteryStatus = "ACTIVE";
    }
    return { status: 200, isCorrect, resolved: isCorrect, mistake: entry };
  }

  // --- Revision Schedule ---
  async getDueRevisions(studentId) {
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM revision_schedule WHERE student_id = $1 ORDER BY review_date ASC", [studentId]);
      return r.rows.map((row) => this.#mapPgRevision(row));
    }
    return [...this.revisions.values()].filter((rev) => rev.studentId === studentId);
  }

  async createRevisionCard(studentId, { topic, subject, examTag, prompt, answer, memoryTip = "" }) {
    const id = crypto.randomUUID();
    const reviewDate = new Date().toISOString();
    if (this.pool) {
      const r = await this.pool.query(
        `INSERT INTO revision_schedule (id, student_id, topic, subject, exam_tag, prompt, answer, memory_tip, review_date, review_interval_days, confidence_score)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, 1, 0) RETURNING *`,
        [id, studentId, topic, subject, examTag, prompt, answer, memoryTip, reviewDate]
      );
      return this.#mapPgRevision(r.rows[0]);
    }
    const card = {
      id,
      studentId,
      topic,
      subject,
      examTag,
      prompt,
      answer,
      memoryTip,
      bucket: "DUE_TODAY",
      reviewDate,
      reviewIntervalDays: 1,
      confidenceScore: 0,
      lastRating: null,
    };
    this.revisions.set(id, card);
    return card;
  }

  async updateRevisionConfidence(studentId, revisionId, rating) {
    const scheduleMap = {
      AGAIN: { days: 0, score: 20, bucket: "OVERDUE" },
      HARD: { days: 1, score: 45, bucket: "DUE_TODAY" },
      GOOD: { days: 3, score: 75, bucket: "UPCOMING" },
      EASY: { days: 7, score: 95, bucket: "UPCOMING" },
    };
    const next = scheduleMap[rating];
    if (!next) return { status: 400 };
    const nextDate = new Date(Date.now() + next.days * 86_400_000).toISOString();

    if (this.pool) {
      const check = await this.pool.query("SELECT student_id FROM revision_schedule WHERE id = $1", [revisionId]);
      if (!check.rows[0]) return { status: 404 };
      if (check.rows[0].student_id !== studentId) return { status: 403 };
      const r = await this.pool.query(
        `UPDATE revision_schedule
         SET review_date = $2, review_interval_days = $3, confidence_score = $4, last_rating = $5
         WHERE id = $1 RETURNING *`,
        [revisionId, nextDate, next.days, next.score, rating]
      );
      return { status: 200, revision: this.#mapPgRevision(r.rows[0]) };
    }
    const card = this.revisions.get(revisionId);
    if (!card) return { status: 404 };
    if (card.studentId !== studentId) return { status: 403 };
    card.reviewDate = nextDate;
    card.reviewIntervalDays = next.days;
    card.confidenceScore = next.score;
    card.lastRating = rating;
    card.bucket = next.bucket;
    return { status: 200, revision: card };
  }

  // --- Achievements ---
  async getAchievements(studentId) {
    if (this.pool) {
      const r = await this.pool.query("SELECT * FROM achievements WHERE student_id = $1 ORDER BY unlock_date DESC", [studentId]);
      return r.rows.map((row) => this.#mapPgAchievement(row));
    }
    return [...this.achievements.values()].filter((a) => a.studentId === studentId);
  }

  async unlockAchievementIfEligible(studentId, key, title, subtitle, xpEarned) {
    if (this.pool) {
      await this.pool.query(
        `INSERT INTO achievements (student_id, achievement_key, title, subtitle, xp_earned)
         VALUES ($1, $2, $3, $4, $5)
         ON CONFLICT (student_id, achievement_key) DO NOTHING`,
        [studentId, key, title, subtitle, xpEarned]
      );
      return;
    }
    const mapKey = `${studentId}:${key}`;
    if (!this.achievements.has(mapKey)) {
      this.achievements.set(mapKey, {
        id: crypto.randomUUID(),
        studentId,
        achievementKey: key,
        title,
        subtitle,
        unlockDate: new Date().toISOString(),
        xpEarned,
      });
    }
  }

  #mapPgUser(row) {
    return {
      id: row.id,
      name: row.name,
      email: row.email,
      passwordHash: row.password_hash,
      emailVerified: Boolean(row.email_verified),
      googleSub: row.google_sub,
      photoUrl: row.profile_image,
      preferredLanguage: row.preferred_language,
      targetExamId: row.target_exam_id,
      dailyQuestionGoal: row.daily_study_goal_questions,
      dailyMinutesGoal: row.daily_study_goal_minutes,
      studyBio: row.study_bio,
      streakDays: row.streak_days,
      xpPoints: row.xp_points,
      createdAt: row.created_at,
      updatedAt: row.updated_at,
    };
  }

  #mapPgExam(row) {
    return {
      id: row.id,
      name: row.name,
      fullName: row.full_name,
      group: row.category_group,
      difficulty: row.difficulty,
      durationLabel: row.duration_label,
      totalMarks: row.total_marks,
      negativeMarking: row.negative_marking,
      marksPerCorrect: Number(row.marks_per_correct ?? 1),
      negativeMarkPerWrong: Number(row.negative_mark_per_wrong ?? 0),
      isPatternVerified: Boolean(row.is_pattern_verified),
      patternSummary: row.pattern_summary,
      subjects: row.subjects,
      syllabus: row.syllabus,
      pyqCount: Number(row.real_pyq_count ?? row.pyq_count ?? 0),
    };
  }

  #mapPgPyq(row) {
    return {
      id: row.id,
      examId: row.exam_id,
      year: row.year,
      subject: row.subject,
      topic: row.topic,
      subtopic: row.subtopic || "",
      difficulty: row.difficulty,
      badge: row.verification_status,
      verificationStatus: row.verification_status,
      questionEn: row.question_en,
      questionTa: row.question_ta,
      options: row.options,
      correctIndex: row.correct_index,
      explanation: row.explanation,
      frequencyCount: row.frequency_count,
      source: row.source,
      contentHash: row.content_hash || "",
      createdByUserId: row.created_by_user_id || null,
    };
  }

  #mapPgAiMessage(row) {
    return {
      id: row.id,
      role: row.role,
      content: row.content,
      text: row.content,
      tag: row.tag,
      examId: row.exam_id,
      language: row.language,
      isError: Boolean(row.is_error),
      citations: Array.isArray(row.citations) ? row.citations : [],
      searchQueries: Array.isArray(row.search_queries) ? row.search_queries : [],
      webSearchUsed: Boolean(row.web_search_used),
      createdAt: row.created_at,
    };
  }

  #mapPgProgress(row) {
    return {
      id: row.id,
      studentId: row.student_id,
      examId: row.exam_id,
      subject: row.subject,
      completedTopics: Number(row.completed_topics ?? 0),
      masteryPercentage: Number(row.mastery_percentage ?? 0),
      questionsPracticed: Number(row.questions_practiced ?? 0),
      correctCount: Number(row.correct_count ?? 0),
      studyTimeSeconds: Number(row.study_time_seconds ?? 0),
      updatedAt: row.updated_at,
    };
  }

  #mapPgMistake(row) {
    return {
      id: row.id,
      studentId: row.student_id,
      questionId: row.question_id,
      lastWrongIndex: Number(row.last_wrong_index ?? 0),
      mistakeCount: Number(row.mistake_count ?? 1),
      mistakeReason: row.mistake_reason || "",
      lastIncorrectAttempt: row.last_incorrect_attempt,
      masteryStatus: row.mastery_status || "ACTIVE",
    };
  }

  #mapPgRevision(row) {
    const rating = row.last_rating || null;
    const interval = Number(row.review_interval_days ?? 1);
    const bucket = rating === "AGAIN" || interval === 0
      ? "OVERDUE"
      : (rating === "GOOD" || rating === "EASY" || interval >= 3 ? "UPCOMING" : "DUE_TODAY");
    return {
      id: row.id,
      studentId: row.student_id,
      topic: row.topic,
      subject: row.subject,
      examTag: row.exam_tag,
      prompt: row.prompt,
      answer: row.answer,
      memoryTip: row.memory_tip || "",
      bucket,
      reviewDate: row.review_date,
      reviewIntervalDays: interval,
      confidenceScore: Number(row.confidence_score ?? 0),
      lastRating: rating,
    };
  }

  #mapPgAchievement(row) {
    return {
      id: row.id,
      studentId: row.student_id,
      achievementKey: row.achievement_key,
      title: row.title,
      subtitle: row.subtitle,
      milestone: row.subtitle || "",
      unlockDate: row.unlock_date,
      xpEarned: Number(row.xp_earned ?? 0),
    };
  }

  #mapPgSession(row) {
    return {
      id: row.id,
      studentId: row.student_id,
      examId: row.exam_id,
      testType: row.test_type,
      title: row.title,
      questionIds: row.question_ids,
      durationSeconds: row.duration_seconds,
      remainingSeconds: row.remaining_seconds,
      startTime: row.start_time,
      completionTime: row.completion_time,
      score: row.score,
      netScoreX100: Number(row.net_score_x100 ?? 0),
      penaltyDeductedX100: Number(row.penalty_deducted_x100 ?? 0),
      patternVerified: Boolean(row.pattern_verified),
      accuracy: row.accuracy,
      status: row.status,
    };
  }
}
