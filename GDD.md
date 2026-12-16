# DarkProject

**Game Design**
**Version:** 0.2.7 | December 15, 2026
**Technology:** Astratto engine  
**World:** The Island of Paradiso.

> Create a person, move to the Island of Paradiso, make a living however you choose, and turn the money, relationships and influence you earn into a life of your own.

**Table of Contents**

- [1. Introduction](#sec-1)
  - [1.1. Scope](#sec-1-1)
  - [1.2. Design Requirements](#sec-1-2)
  - [1.3. Specification Organization](#sec-1-3)
  - [1.4. Type Conventions](#sec-1-4)
- [2. Specification](#sec-2)
  - [2.1. Concept and Design Principles](#sec-2-1)
  - [2.2. Game Structure and Objectives](#sec-2-2)
    - [2.2.1. Progression and Objectives](#sec-2-2-1)
  - [2.3. Player and Action](#sec-2-3)
- [3. Game World](#sec-3)
  - [3.1. World and Geography](#sec-3-1)
    - [3.1.1. Island geography, counties and districts](#sec-3-1-1)
    - [3.1.2. Regional weather and atmosphere](#sec-3-1-2)
  - [3.2. Facility Types](#sec-3-2)
  - [3.3. World Content](#sec-3-3)
    - [3.3.1. Locations](#sec-3-3-1)
    - [3.3.2. Residents and Initial Population](#sec-3-3-2)
- [4. Gameplay Systems and Mechanics](#sec-4)
  - [4.1. Character Creation and Appearance](#sec-4-1)
    - [4.1.1. Equipment-driven character models](#sec-4-1-1)
    - [4.1.2. Mandatory appearance catalog and mask slot](#sec-4-1-2)
  - [4.2. Property and Safehouses](#sec-4-2)
  - [4.3. Wardrobe and Appearance Services](#sec-4-3)
    - [4.3.1. Required uniform and outfit assets](#sec-4-3-1)
  - [4.4. Needs and Food](#sec-4-4)
    - [4.4.1. Restaurant, cafe and fast-food service](#sec-4-4-1)
  - [4.5. Relationships and Personal Life](#sec-4-5)
    - [4.5.1. Directional relationship records and status](#sec-4-5-1)
    - [4.5.2. Preferences, compatibility and discovered identity](#sec-4-5-2)
    - [4.5.3. Conversation and social actions](#sec-4-5-3)
    - [4.5.4. Attraction, romance and commitment](#sec-4-5-4)
    - [4.5.5. Memories, emotion and conflict](#sec-4-5-5)
    - [4.5.6. Social information, circles and reciprocal favors](#sec-4-5-6)
    - [4.5.7. Social activities, outings and recreation](#sec-4-5-7)
    - [4.5.8. NPC social initiative and independent life](#sec-4-5-8)
    - [4.5.9. Aspirations and personal motivations](#sec-4-5-9)
    - [4.5.10. Household boundaries and pets](#sec-4-5-10)
  - [4.6. Economy, Money, Banking and Business](#sec-4-6)
    - [4.6.1. Economic model](#sec-4-6-1)
    - [4.6.2. Player money system](#sec-4-6-2)
    - [4.6.3. Businesses and employment](#sec-4-6-3)
    - [4.6.4. A living-cost economy and customization market](#sec-4-6-4)
    - [4.6.5. Taxation, government finance and public payroll](#sec-4-6-5)
    - [4.6.6. Financial obligations, property costs, appraisal and reporting](#sec-4-6-6)
    - [4.6.7. Banking and Finance Engineering Integration](#sec-4-6-7)
  - [4.7. Factions, Careers and Progression](#sec-4-7)
    - [4.7.1. Residents have memberships and agreements, not Roles](#sec-4-7-1)
    - [4.7.2. Existing organizations and five tiers](#sec-4-7-2)
    - [4.7.3. Compatible membership](#sec-4-7-3)
    - [4.7.4. Entry, exit and promotion](#sec-4-7-4)
    - [4.7.5. Employment and business restrictions](#sec-4-7-5)
    - [4.7.6. Orders, crews and ownership](#sec-4-7-6)
    - [4.7.7. Reputation and personal knowledge](#sec-4-7-7)
    - [4.7.8. Progression scenario and concrete gates](#sec-4-7-8)
    - [4.7.9. Government faction, executive authority and election](#sec-4-7-9)
    - [4.7.10. Military service, roster, recruitment and weekly replacement](#sec-4-7-10)
    - [4.7.11. Personal crews, companions and loyalty](#sec-4-7-11)
    - [4.7.12. Italian Mafia Founding Scenario](#sec-4-7-12)
    - [4.7.13. Government and Military Engineering Integration](#sec-4-7-13)
  - [4.8. Illicit Commodity Trading](#sec-4-8)
    - [4.8.1. Purpose and access](#sec-4-8-1)
    - [4.8.2. Six commodities and risk ordering](#sec-4-8-2)
    - [4.8.3. Dealers, stock and quotations](#sec-4-8-3)
    - [4.8.4. Buying minigame — supplier package negotiation](#sec-4-8-4)
    - [4.8.5. Selling minigame — timed customer order fulfillment](#sec-4-8-5)
    - [4.8.6. Shared transaction contract](#sec-4-8-6)
    - [4.8.7. Inventory, confiscation and cost basis](#sec-4-8-7)
    - [4.8.8. Events, progression and feedback](#sec-4-8-8)
    - [4.8.9. Implementation boundary](#sec-4-8-9)
  - [4.9. Living World, Faction Operations and Missions](#sec-4-9)
    - [4.9.1. One island, whether observed or not](#sec-4-9-1)
    - [4.9.2. Bounded faction operations](#sec-4-9-2)
    - [4.9.3. Protected characters, succession and continuity](#sec-4-9-3)
    - [4.9.4. Authored mission model](#sec-4-9-4)
    - [4.9.5. Objectives, rewards and retries](#sec-4-9-5)
    - [4.9.6. Required mission and encounter content](#sec-4-9-6)
    - [4.9.7. Initial promotion mission packets](#sec-4-9-7)
  - [4.10. Personality System](#sec-4-10)
    - [4.10.1. Purpose and required behavior](#sec-4-10-1)
    - [4.10.2. Identity, configuration and individual generation](#sec-4-10-2)
    - [4.10.3. Temperament and resident archetypes](#sec-4-10-3)
    - [4.10.4. Observable identity and KLASP descriptors](#sec-4-10-4)
    - [4.10.5. Perception, event impact and knowledge](#sec-4-10-5)
    - [4.10.6. Event fear and continuous fear profiles](#sec-4-10-6)
    - [4.10.7. Motivation slots, mood and directed state](#sec-4-10-7)
    - [4.10.8. Response selection and task execution](#sec-4-10-8)
    - [4.10.9. Human flee profile and contextual execution](#sec-4-10-9)
    - [4.10.10. Social interaction and escalation](#sec-4-10-10)
    - [4.10.11. Learning, memory and group influence](#sec-4-10-11)
    - [4.10.12. Schedules, needs and autonomy](#sec-4-10-12)
    - [4.10.13. Importance, simulation detail and performance](#sec-4-10-13)
    - [4.10.14. Personality service boundary](#sec-4-10-14)
    - [4.10.15. Personality Engineering Integration](#sec-4-10-15)
  - [4.11. Population and Presentation](#sec-4-11)
  - [4.12. Adversaries and Recurring Characters](#sec-4-12)
    - [4.12.1. Purpose, eligibility and state ownership](#sec-4-12-1)
    - [4.12.2. Character generation, traits and adaptation](#sec-4-12-2)
    - [4.12.3. Historical events, knowledge and significance](#sec-4-12-3)
    - [4.12.4. NPC careers and organizational changes](#sec-4-12-4)
    - [4.12.5. Autonomous objectives and abstract resolution](#sec-4-12-5)
    - [4.12.6. Defeat, recovery and recurring rivals](#sec-4-12-6)
    - [4.12.7. Narrative Director, encounter pacing and presentation](#sec-4-12-7)
  - [4.13. KLASP: Contextual Interaction](#sec-4-13)
    - [4.13.1. Activation and targeting](#sec-4-13-1)
    - [4.13.2. Input modes and action arbitration](#sec-4-13-2)
    - [4.13.3. Contextual action definitions and prompts](#sec-4-13-3)
    - [4.13.4. Social intent and NPC response](#sec-4-13-4)
    - [4.13.5. Execution and physical handover](#sec-4-13-5)
    - [4.13.6. Interaction service contract](#sec-4-13-6)
    - [4.13.7. Eligible world-prop manipulation](#sec-4-13-7)
    - [4.13.8. Presentation Isolation and Container Interfaces](#sec-4-13-8)
  - [4.14. Inventory, Equipment and Storage](#sec-4-14)
    - [4.14.1. Capacity and item representation](#sec-4-14-1)
    - [4.14.2. Placement, rotation, swapping and transfer](#sec-4-14-2)
    - [4.14.3. Bags and nested containers](#sec-4-14-3)
    - [4.14.4. Equipment and action access](#sec-4-14-4)
    - [4.14.5. Five-item hotbar](#sec-4-14-5)
    - [4.14.6. Storage, automation and workstation contracts](#sec-4-14-6)
    - [4.14.7. Inventory transaction outcomes](#sec-4-14-7)
  - [4.15. Phone System](#sec-4-15)
    - [4.15.1. Device catalog, acquisition and ownership](#sec-4-15-1)
    - [4.15.2. Exactly six applications](#sec-4-15-2)
    - [4.15.3. Brand-specific interaction and presentation](#sec-4-15-3)
    - [4.15.4. Physical device and render-to-texture architecture](#sec-4-15-4)
    - [4.15.5. Lifecycle, controls and clock policy](#sec-4-15-5)
    - [4.15.6. Camera and save-contained photographs](#sec-4-15-6)
    - [4.15.7. Service boundaries and implementation layout](#sec-4-15-7)
    - [4.15.8. Paradiso behavior contracts](#sec-4-15-8)
  - [4.16. Social Profile](#sec-4-16)
  - [4.17. Weapons and Loadout](#sec-4-17)
    - [4.17.1. Weapon Ownership, Categories and Loadout](#sec-4-17-1)
    - [4.17.2. Gunstore Modification and Appearance](#sec-4-17-2)
  - [4.18. Combat and Movement](#sec-4-18)
    - [4.18.1. Combat Controller and action arbitration](#sec-4-18-1)
    - [4.18.2. Gunplay](#sec-4-18-2)
    - [4.18.3. Melee combat](#sec-4-18-3)
    - [4.18.4. Animation and locomotion](#sec-4-18-4)
    - [4.18.5. Damage, armor, injury and reactions](#sec-4-18-5)
    - [4.18.6. Cover system](#sec-4-18-6)
    - [4.18.7. Weapon and throwable actions](#sec-4-18-7)
    - [4.18.8. NPC combat AI](#sec-4-18-8)
    - [4.18.9. Materials and environmental interaction](#sec-4-18-9)
    - [4.18.10. Combat Focus](#sec-4-18-10)
    - [4.18.11. Camera, feedback and accessibility](#sec-4-18-11)
    - [4.18.12. Logical architecture](#sec-4-18-12)
    - [4.18.13. Execution pipeline](#sec-4-18-13)
  - [4.19. Crime, Police and Custody](#sec-4-19)
    - [4.19.1. Wanted/Heat System — unified warrant and enforcement](#sec-4-19-1)
    - [4.19.2. Police authority](#sec-4-19-2)
    - [4.19.3. Arrest, booking and destination](#sec-4-19-3)
    - [4.19.4. County Jail and State Prison](#sec-4-19-4)
    - [4.19.5. Death during pursuit, in custody or while fugitive](#sec-4-19-5)
    - [4.19.6. Bounded high-tier enforcement](#sec-4-19-6)
    - [4.19.7. Offense catalog and response scenario](#sec-4-19-7)
    - [4.19.8. Response behavior and command simulation](#sec-4-19-8)
    - [4.19.9. Death and Arrest Consequences](#sec-4-19-9)
    - [4.19.10. Wanted and Heat Engineering Integration](#sec-4-19-10)
    - [4.19.11. Custody and Recovery Algorithm](#sec-4-19-11)
  - [4.20. Buildings, Security and World Objects](#sec-4-20)
    - [4.20.1. Building lifecycle, ownership and simulation](#sec-4-20-1)
    - [4.20.2. Security architecture](#sec-4-20-2)
    - [4.20.3. Observation, recording and law integration](#sec-4-20-3)
    - [4.20.4. Shared interactable object specification](#sec-4-20-4)
    - [4.20.5. Implementation contracts and integration](#sec-4-20-5)
    - [4.20.6. Facility behavior contracts](#sec-4-20-6)
  - [4.21. Casino and Gambling System](#sec-4-21)
    - [4.21.1. Scope, venues and access](#sec-4-21-1)
    - [4.21.2. Money, chips, exposure and settlement](#sec-4-21-2)
    - [4.21.3. Two authentic GUI versions and physical presentation](#sec-4-21-3)
    - [4.21.4. Slots (three distinct configurations)](#sec-4-21-4)
    - [4.21.5. Three Card Poker](#sec-4-21-5)
    - [4.21.6. Texas Hold'em](#sec-4-21-6)
    - [4.21.7. Blackjack](#sec-4-21-7)
    - [4.21.8. Dominoes](#sec-4-21-8)
    - [4.21.9. Roulette and even/odd](#sec-4-21-9)
    - [4.21.10. Craps](#sec-4-21-10)
    - [4.21.11. Baccarat](#sec-4-21-11)
    - [4.21.12. Resident AI and autonomous operation](#sec-4-21-12)
    - [4.21.13. Ownership, staffing and management](#sec-4-21-13)
    - [4.21.14. Italian Lottery and faction/private games](#sec-4-21-14)
    - [4.21.15. Engineering, persistence and validation](#sec-4-21-15)
  - [4.22. Sports, recreation and outdoor activities](#sec-4-22)
    - [4.22.1. Shared recreation lifecycle and venue contracts](#sec-4-22-1)
    - [4.22.2. Basketball](#sec-4-22-2)
    - [4.22.3. Bowling](#sec-4-22-3)
    - [4.22.4. Pool (billiards)](#sec-4-22-4)
    - [4.22.5. Darts](#sec-4-22-5)
    - [4.22.6. Golf](#sec-4-22-6)
    - [4.22.7. Miniature golf](#sec-4-22-7)
    - [4.22.8. Tennis](#sec-4-22-8)
    - [4.22.9. Cage fighting](#sec-4-22-9)
    - [4.22.10. Wrestling](#sec-4-22-10)
    - [4.22.11. Fishing](#sec-4-22-11)
    - [4.22.12. Hunting](#sec-4-22-12)
    - [4.22.13. Engineering, persistence and acceptance boundary](#sec-4-22-13)
- [5. Front End](#sec-5)
  - [5.1. Screen Display and HUD](#sec-5-1)
  - [5.2. Minimap and Warnings](#sec-5-2)
  - [5.3. Inventory, Weapon Selector and Menus](#sec-5-3)
    - [5.3.1. Firearm selector drop and recovery](#sec-5-3-1)
  - [5.4. Time and Interaction](#sec-5-4)
  - [5.5. Phone, Journal and Accessibility](#sec-5-5)
- [6. Technical Specification](#sec-6)
  - [6.1. Target and Development System](#sec-6-1)
    - [6.1.1. System boundary](#sec-6-1-1)
    - [6.1.2. Logical project boundary](#sec-6-1-2)
    - [6.1.3. Reuse map and adaptation targets](#sec-6-1-3)
    - [6.1.4. Runtime compatibility](#sec-6-1-4)
  - [6.2. Simulation and Data Storage](#sec-6-2)
    - [6.2.1. Timing domains](#sec-6-2-1)
    - [6.2.2. Required save state](#sec-6-2-2)
    - [6.2.3. Invariants](#sec-6-2-3)
  - [6.3. Shared Engineering Contracts](#sec-6-3)
    - [6.3.1. Authoritative state ownership](#sec-6-3-1)
    - [6.3.2. Minimum records](#sec-6-3-2)
    - [6.3.3. Command and event contract](#sec-6-3-3)
    - [6.3.4. Authority resolution](#sec-6-3-4)
    - [6.3.5. Knowledge resolution](#sec-6-3-5)
    - [6.3.6. Cross-system interruption and reservation cleanup](#sec-6-3-6)
    - [6.3.7. Versioning and legacy migration](#sec-6-3-7)
  - [6.4. Configuration](#sec-6-4)
    - [6.4.1. Canonical design decisions](#sec-6-4-1)
    - [6.4.2. Initial configuration and deterministic content selection](#sec-6-4-2)
    - [6.4.3. Game Tuning and Behavior Standard](#sec-6-4-3)
  - [6.5. Social and Financial Continuity](#sec-6-5)
- [7. Development](#sec-7)
  - [7.1. Current Requirements and Future Expansion](#sec-7-1)
  - [7.2. Gameplay Validation](#sec-7-2)
    - [7.2.1. Observable gameplay outcomes](#sec-7-2-1)
    - [7.2.2. Response, medical and food behavior contracts](#sec-7-2-2)
    - [7.2.3. Career, labor and public-finance behavior contracts](#sec-7-2-3)
    - [7.2.4. Personality behavior contracts](#sec-7-2-4)
    - [7.2.5. Government and Military behavior contracts](#sec-7-2-5)
    - [7.2.6. Case, equipment and resident behavior contracts](#sec-7-2-6)
    - [7.2.7. Integrated clock, island, economy and recurring-character contracts](#sec-7-2-7)
    - [7.2.8. Additional System Validation](#sec-7-2-8)
    - [7.2.9. Gambling and Casino Validation](#sec-7-2-9)
    - [7.2.10. Sports and Recreation Validation](#sec-7-2-10)
  - [7.3. Diagnostics and Content Validation](#sec-7-3)
  - [7.4. Design Queries](#sec-7-4)

---

<a id="sec-1"></a>
## 1. Introduction

<a id="sec-1-1"></a>
### 1.1. Scope

**Specification conventions:** GDD.md defines the authoritative game rules. All described current gameplay systems coexist in a single persistent simulation; explicitly identified future expansions are outside the current design. Player participation is elective. Numerical values are initial binding configuration unless an explicit override is defined; change them only through versioned configuration. Jobs are agreements, factions are memberships, authority is a validated permission. Identity, knowledge, property, money and time remain canonical across all systems.

<a id="sec-1-2"></a>
### 1.2. Design Requirements

Development and release follow [§3.1.1](#sec-3-1-1). Agency staffing uses continuous coverage requirements, with varied department sizes and district populations, defined ranks, manageable spans of control and one island Regional Tactical Team. The world day lasts 96 minutes; rent and Bills are weekly with proportional costs. Recurring characters, eligible NPC succession, voluntary personal crews and frequent but physically credible cinematic encounters operate within the persistent simulation. Current rules and configuration tables are authoritative. Monetary rates, legal identity, consent and single-owner state remain shared across all features.

<a id="sec-1-3"></a>
### 1.3. Specification Organization

The specification is organized into seven sections. Gameplay systems define independent requirements with cross-references to shared engineering contracts, validation scenarios and unresolved design queries.

<a id="sec-1-4"></a>
### 1.4. Type Conventions

Numbered sections identify specifications. Links marked § refer to their current section numbers. Statements describing player capabilities, required behavior, configuration and validation are binding as defined in Scope. Future features and historical migrations retain their stated status. Engineering requirements are retained beside their systems when specific to them; shared services are specified in Section 6. Validation scenarios in Section 7 repeat important requirements deliberately as tests.

<a id="sec-2"></a>
## 2. Specification

<a id="sec-2-1"></a>
### 2.1. Concept and Design Principles

DarkProject is a stylized modern-life immersive simulation combining an island-life sandbox, persistent residents, independent livelihoods, organized factions and consequential personal life.

The player creates one resident and lives among the inhabitants of Paradiso, initially in Paradise City. They can work ordinary jobs, operate businesses, join existing factions, take illicit opportunities, become a police officer or remain unaffiliated. Wealth, appearance, friendship, romance, ownership, influence and a comfortable life are valid ambitions. The game does not prescribe a correct lifestyle.

The creative approach prioritizes believable character behavior, physical presence, memorable places, reactive encounters and deliberate presentation. The island is shaped by four formal factions: Law Enforcement, the Union, the Italian Mafia and the Government. Their authority derives respectively from law, collective employment interests, family relationships/commercial influence and public administration. The Military is a separately joinable Government service with its own five-rank career, not a fifth formal faction. All five careers share a persistent population and economy; their powers do not substitute for one another. Taxable activity funds actual public operations. Simulate what makes the town credible, automate repetitive administration and present meaningful consequences through people, places and behavior. Important characters have authored personalities, routines and obligations distinct from their rank. Ambient routines and systemic encounters support authored character moments; objectives evaluate valid outcomes rather than unnecessarily prescribing routes or inputs. DarkProject uses its own characters, world and interface. When priorities conflict, believable world behavior and player freedom take precedence; authored missions support that sandbox. The town should remain interesting without an active assignment.

| Design pillar | Practical meaning |
|---|---|
| Freedom of identity | Appearance, livelihood, affiliations and conduct emerge through play. No class or Role selection. |
| A believable living town | Residents have schedules, possessions, relationships, knowledge and reasons to act. |
| Connected systems | Combat, crime, trade, work, custody and reputation share people, items, money and time. |
| Earned authority | Five-tier faction progression gives real command over eligible NPCs and controlled assets. |
| Meaningful consequences | Injuries, obligations, betrayal, imprisonment and economic loss change future opportunities. |
| A life worth investing in | Earnings buy useful property, equipment, appearance and social possibilities. |
| Responsive physical play | Movement and combat feel deliberate without ignoring input or trapping the player in excessive animation. |
| Functional completeness before content volume | Follow the development and release requirements in [§3.1.1](#sec-3-1-1). |

**World constraints:** First- and third-person control of the same persistent character; active melee combat is exclusively third person ([§4.18.3](#sec-4-18-3)). Paradiso supports pedestrian travel; drivable cars, motorcycles, bicycles, traffic and vehicle pursuit are reserved for future expansion. Road, jurisdiction and storage references accommodate later transport. No current objective requires a vehicle.

**Player experience:** A resident can earn, spend, manage possessions, form relationships, join organizations, advance into command, fight, trade, face pursuit or custody, and continue living in the same island society. All outcomes use persistent world state and funded transactions.

<a id="sec-2-2"></a>
### 2.2. Game Structure and Objectives

<a id="sec-2-2-1"></a>
#### 2.2.1. Progression and Objectives

**Shared loop:** Create a resident → explore → meet people and find opportunities → earn money, status and relationships → improve lifestyle → pursue new ambitions. New ambitions lead back into exploration and greater opportunities or risks.

Money is the shared resource across most livelihoods, but not the only reward. Access, trust, rank, relationships and ownership open opportunities that money alone cannot purchase.

| Lifestyle | Repeating activity | Rewards and reinvestment |
|---|---|---|
| Employee / civilian | Find work → complete shifts or tasks → collect wages → meet needs | Clothing, housing, equipment, savings, new opportunities |
| Entrepreneur | Rent or acquire premises → procure stock → sell goods → pay expenses → reinvest | Profit, employees, larger businesses, influence |
| Independent criminal | Discover illicit opportunities → commit or avoid offenses → manage consequences | Illicit income, contacts, equipment, legal and social risk |
| Union member | Work → earn enhanced wages → represent workers → resolve disputes → advance in rank | Higher eligible job pay, trust, representation and organizational responsibility |
| Italian Mafia member | Earn trust → perform assignments → advance in rank → recruit or direct others | Income, access, loyalty, commercial influence and crew |
| Police officer | Accept calls → investigate → apply lawful authority → resolve cases | Salary, promotions, trust and responsibility |
| Government official | Review records → complete public assignments → administer budgets → seek election | Salary, approval, administrative responsibility and executive authority |
| Military service | Enlist → train → complete funded duties → qualify for command → support authorized emergencies | Salary, readiness, promotions and service responsibility |
| Recreation / outdoor life | Discover venues → practice → complete activities → improve records or share outings | Enjoyment, skill, social memories and funded eligible rewards |
| Social / domestic life | Meet needs → form bonds → share time and resources → maintain commitments | Friends, partners, roommates, comfort and personal goals |

The loops coexist. Employment, business ownership, faction membership and rank are independent records. Citizens describes residents living without a formal faction affiliation; it is not a selected class or a membership that grants powers. Physical actions are not gated by occupation. Employment and faction obligations can conflict, and specific positions impose explicit restrictions under [§4.7](#sec-4-7). Membership never grants permission to use another person's inventory or money without authorization.

<a id="sec-2-3"></a>
### 2.3. Player and Action

The player will control one persistent resident in either first or third person, except active melee combat, which requires third person. Character creation, arrival, actions, employment, affiliations and personal life are specified in the independent gameplay specifications in Section 4. The world and its locations are specified in Section 3. Screen presentation and controls are specified in Section 5.

<a id="sec-3"></a>
## 3. Game World

<a id="sec-3-1"></a>
### 3.1. World and Geography

Every placed building must have an authored gameplay purpose, even when closed, vacant or temporarily inaccessible. A home supports domestic life; a vacant unit supports leasing; a public building supports services; a commercial building supports goods, jobs or entertainment; faction premises support operations. Decorative façades are scenery, not advertised enterable buildings. Do not require every room to contain a minigame. Reuse ProjectRPG exterior placement, doors, interior transitions, collision, navigation and streaming wherever verified; DarkProject supplies modern content and persistent gameplay rules. No second interior engine.

A county is a geographic/service grouping with a stable ID, four named districts and city/county law-agency references. Paradiso is the whole island, not a county. Each county has its own Sheriff’s Office and county police station, County Jail, Hospital and Bank; its main city has a distinct Police Department/station. City and county stations can share a civic complex but retain separate facilities, rosters, command and accounts. One State Prison serves the island. All applicable facility types in [§3.2](#sec-3-2) must function; compatible services may share shells with distinct records. County boundaries never reset cases, ownership or obligations, and unavailable facilities cannot supply phantom services.

<a id="sec-3-1-1"></a>
#### 3.1.1. Island geography, counties and districts

The Island of Paradiso consists of Tropica, Chabola, Rocosa and Paramo Counties. Each has one main city and four named districts: downtown, residential, government and factories. District type describes the dominant land use, not an exclusive zoning rule; essential shops, homes and public access can coexist. Use immutable county/city/district IDs, with display names independently localizable. County cultures describe places and institutions, never prescribe a resident's ethnicity, personality, wealth or criminality.

| County / main city | Character, culture and architecture | Climate and landscape |
|---|---|---|
| Tropica County / Paradise City | A bright coastal metropolis with beach promenades, outdoor cafes, music spilling from courtyards, a strong hospitality economy and neighborhoods built around waterfront life. Pastel geometric hotels, shaded verandas, breezeways, lush gardens, glass towers and low-rise stucco streets meet working docks and humid backstreets. Civic life balances tourism, neighborhood identity and year-round outdoor gathering. | Warm maritime air, reliable sea breezes, humid wet periods and quick showers; greener windward slopes contrast with sunny sheltered coasts. Storms bring cloud, wind and rain without turning every district into identical weather. |
| Chabola County / Scab City | A sprawling inland commercial and cultural center with tree-lined neighborhoods, porch-front houses, red-brick workshops, converted warehouses, modern business towers and a lively independent music, food and community-business scene. Neighborhood pride, industrial labor and ambitious new development create distinct local interests. The city name is a place name, not a judgment about its residents. | Humid subtropical lowlands and rolling wooded ground; hot wet summers, thunderstorm-prone afternoons and cooler, damp winters. Deep shade and green corridors separate denser commercial blocks. |
| Rocosa County / Rockmore | A layered hill city of stone streets, public squares, fountains, arcades, terracotta roofs and civic courtyards. Dense old neighborhoods surround monumental government buildings, markets, small family businesses and newer industrial outskirts. Street dining, craft traditions, local festivals and public debate give daily life a communal rhythm. | Sheltered rocky hills with dry sunny summers and mild wetter winters; bright exposed squares, cool shaded alleys and occasional morning mist. Ancient-looking structures are original fictional civic heritage. |
| Paramo County / Suerte | An arid entertainment and logistics county organized around illuminated resort avenues, casinos, theatrical venues and night markets, with practical residential blocks and service yards beyond the spectacle. Neon signage, sculptural hotels, shaded pedestrian arcades, desert-modern homes and warehouse corridors contrast public luxury with the work sustaining it. | Hot, dry, sun-exposed days and cooler nights; sparse vegetation, dusty ridgelines, infrequent intense showers and occasional windblown haze. Water-conscious landscaping and shaded walking routes shape public space. |

| County | Downtown district | Residential district | Government district | Factories district |
|---|---|---|---|---|
| Tropica | Coral Mile — waterfront commerce, hotels and nightlife | Palmhaven — verandas, gardens and neighborhood shops | Civic Key — courtside plazas, administration and public services | Tideworks — dock warehouses, repair yards and processing sheds |
| Chabola | Junction Heights — offices, performance venues and market streets | Canopy Park — leafy blocks, porches and community spaces | Charter Square — brick civic halls and public-service campuses | Foundry Belt — rail-era warehouses, fabrication and distribution |
| Rocosa | Piazza Aurea — stone plazas, arcades and street markets | Olive Steps — terraced homes and courtyard lanes | Forum Hill — ceremonial civic avenues and administration | Kilnside — workshops, depots and modern production halls |
| Paramo | Mirage Row — resorts, casinos and neon promenades | Mesa Gardens — shaded homes and neighborhood courts | Meridian Center — desert-modern civic buildings and service plazas | Cinder Flats — logistics depots, light industry and maintenance yards |

**District resident populations — new-game allocation (including the player; sums to 500).**

| County (total) | Downtown district | Residential district | Government district | Factories district | County total |
|---|---|---|---|---|---|
| Tropica (170) | Coral Mile — 50 | Palmhaven — 45 | Civic Key — 40 | Tideworks — 35 | 170 |
| Chabola (140) | Junction Heights — 42 | Canopy Park — 38 | Charter Square — 32 | Foundry Belt — 28 | 140 |
| Rocosa (105) | Piazza Aurea — 32 | Olive Steps — 28 | Forum Hill — 25 | Kilnside — 20 | 105 |
| Paramo (85) | Mirage Row — 28 | Mesa Gardens — 22 | Meridian Center — 20 | Cinder Flats — 15 | 85 |
| Island total | — | — | — | — | 500 |

Read each district number as residents whose home district is that district at new-game initialization, including Law Enforcement assigned to that county’s agencies, Government and Military personnel housed there, civilians and the player’s home slot. County totals are deliberately varied: Tropica holds 34% of the island (170), Chabola 28% (140), Rocosa 21% (105) and Paramo 17% (85). Government personnel are housed mainly in government districts and Military personnel mainly in factories districts (base, logistics and yards); city police are housed mainly in downtown and government districts and sheriff personnel in government districts.

**Development and release scope.** DevMap is the non-shipped development proving ground, using compact or placeholder geography and the same simulation, rosters, population cap and contracts as Paradiso. DevMap will support and validate everything that Paradiso will support, including every system, mechanic, service, facility type, asset type, model, texture, jurisdiction, interaction and technical contract. Any future feature intended for Paradiso must first be implemented and proven on DevMap; features explicitly deferred elsewhere in this specification remain deferred until their own development phase. DevMap is not in-universe, not a fifth county and not part of the 500-person Paradiso population. Once the launch scope is proven on DevMap, Paradiso will be built and validated for release with all four counties, four main cities and 16 districts playable, with their configured populations, facilities and agencies operational. There will be no Tropica-only release or staged county rollout. DevMap need not reproduce Paradiso’s finished geography, but must provide representative test locations and assets sufficient to exercise every supported capability, including intercounty behavior.

Every main city has a City Police Department led by its Chief; every county has its own county station and Sheriff, with actual pursuit involvement at five or six stars ([§4.19.8.1.1](#sec-4-19-8-1-1)). Department sizes are varied by county ([§4.19.8.1](#sec-4-19-8-1)): Paradise City is largest, Suerte is smallest. These agencies share the Law Enforcement faction and the island justice framework. Government and Military headquarters and the single State Prison are island-level institutions. County development cannot multiply public money, Military units or existing residents. Pedestrian travel is current scope; future vehicle routes may be reserved in map data but cannot be required for current tasks.

<a id="sec-3-1-2"></a>
#### 3.1.2. Regional weather and atmosphere

Weather is a data-driven state machine, not full atmospheric physics. One island controller advances on world time; county and district climate profiles modify probabilities and intensity without running independent clocks. Canonical states are Clear, Partly Cloudy, Overcast, Showers, Heavy Rain, Storm and Fog/Mist. Coastal rough-sea appearance is a separate visual tag, not a second weather state or a playable surf system. Summit snow, volcanic haze, weather injuries, flooding, slippery terrain, temperature meters and weather-driven route closures are deferred. No real-world place names or unsupported volcanic/snow regions are implied by the climate catalog.

Evaluate transitions every world hour with a saved seeded draw, minimum state residence two hours and a smooth ten-world-minute transition. At each eligible evaluation retain the state with probability .60; otherwise select from the county season weights, excluding the current state and renormalizing. Initial wet-season weights in the state order above are 15/15/20/25/12/8/5; dry-season weights are 35/25/15/12/5/3/5. Initial season is Dry; alternate Dry and Wet every 28 world days, preserving the same Monday epoch and independent seven-day billing schedule. Future art may express additional seasonal variants without another simulation calendar.

The island controller samples a base profile; county biases multiply wet-state weights (Showers/Heavy Rain/Storm) by Tropica 1.15, Chabola 1.20, Rocosa .80 and Paramo .35, then renormalize. Dry-season Rocosa uses .60 instead of .80. Persist each county's conditional draw at the same global evaluation boundary. Local windward/leeward tags multiply precipitation intensity by 1.25/.60; inland/high ground can raise fog density, but cannot enable snow. Clamp precipitation intensity to [0,1]. These are fictional world-tuning values, not a physical climate prediction.

State targets specify cloud cover, precipitation, fog, wind, wetness and lighting. Visibility multipliers for effective visual observation distance are Clear/Partly Cloudy 1.0, Overcast .95, Showers .85, Heavy Rain .65, Storm .55 and Fog .50. Interpolate through the transition; combine regional weather into one clamped local multiplier, rather than stacking penalties once for county and again for district. Apply equally to player-visible presentation, NPC sight and camera evidence acquisition. Existing confirmed knowledge is not erased; weather cannot fabricate witness coverage or bypass independent legal grounds. It does not multiply weapon damage, magically conceal audible incidents or guarantee stealth.

Wetness grows from 0 to 1 over five world minutes in full rain and dries over 30 rain-free world minutes, modified by sheltered exposure. Clothing, foliage, puddles and surfaces show wetness without inventory damage or status debuffs. Wind changes cloud drift, rain streaks, vegetation and sound; it does not change movement speed in this release. Sun position drives light and rainbow eligibility; a post-shower rainbow is a seeded cosmetic opportunity, never a gameplay reward.

At precipitation intensity ≥.5 or Storm, discretionary outdoor social/recreation tasks seek a reachable shelter anchor or propose a reschedule. Essential work, policing, medical care and accepted mission commitments replan through their normal priority and safety rules; rain cannot silently cancel a funded shift, close every shop or fail a player mission. Interruptions preserve earned work and committed costs; no wages for time not worked. Indoor fallback requires real access/capacity. On return to suitable weather, resume only if the schedule, willingness and reservations still permit it. Weather applies offscreen through the same zones and event timestamps.

Rendering consumes an authoritative weather snapshot. Use layered clouds, interpolated sky/light parameters, regional fog maps, wind-driven particles, surface wetness and optional volumetric sampling/temporal reprojection within measured graphics budgets. A low-cost quality tier preserves visibility and gameplay effects; the technical data texture is a rendering cache, not saved world truth. Serialize state, transition endpoints/start time, season index, region tags, wetness aggregates, event IDs and random streams. Reload reconstructs the same atmosphere without rerolling weather or restarting a transition. Weather never advances in modal pause or offline time.

<a id="sec-3-2"></a>
### 3.2. Facility Types

| Facility | Core player and NPC gameplay | Required stations / zones | Initial security profile |
|---|---|---|---|
| Police Station (per county) | Report incidents, police employment, dispatch, case review, evidence processing, authorized equipment issue and departmental budget review | Public desk, briefing/duty room, evidence storage, staff area, Regional Tactical readiness area, administrative workstation | Both, high |
| County Jail (per county) | Booking, 3–10 minute custody, sleep-to-release, three facility work activities, designed escape and discharge ([§4.19](#sec-4-19)) | Intake, cells, common room, beds, kitchen counter, laundry station, cleaning anchor and bin, reclaim storage | Both, high |
| Hospital (per county) | Recovery, doctors, nurses, EMT dispatch and medical work | Reception, treatment, supplies, EMT duty station, recovery marker | CCTV, medium |
| Restaurant / cafe / fast food | Order, Greet, Tip, food service, finite physical register funds | Menu counter, till, kitchen/stock, seating | Alarm, basic |
| Bank (per county) | Teller account opening/withdrawals, deposits, account history, fee repayment, ATM and funded teller work | Public banking area, ATM, staff office | Both, high |
| State Prison (one map-wide) | 10–20 minute custody, labor, active service, designed escape and release ([§4.19](#sec-4-19)) | Intake, cells, kitchen counter, laundry station, two cleaning zones and bin, infirmary, reclaim | Both, high |
| Convenience Store | Quick meals/basic goods, cashier shifts, finite sales and restocking | Counter, shelves, stockroom | Alarm, basic |
| Grocery Store | Food variety, needs provisioning, stock handling and management scenario | Checkout, food shelves, stockroom | Both, medium |
| Jewelry Store | Buy visible accessories, trade high-value stock, retail work | Displays, checkout, staff storage | Both, high |
| Clothing Store | Buy actual garments, preview and equip, save outfits and work retail | Fitting room, wardrobe interface, stockroom | CCTV, medium |
| Tattoo Parlor | Preview and purchase persistent body attributes, qualified service work | Service chair, supply container | Alarm, basic |
| Pawn Shop | Buy and sell supported owned used goods, appraisal and resale | Counter, inspection, finite used stock | Both, medium |
| Casino | Full playable gambling catalog, funded employment and transferable casino business ([§4.21](#sec-4-21)) | Three slot types, seven table types, cashier, staff office, funded cash storage and seating | Both, high |
| Sports / recreation center | Basketball, bowling, pool, darts, tennis, wrestling, boxing/discipline practice and sanctioned cage tournament | Court, lane/pins, table, board, ring/cage, equipment storage, seating and entry anchors | Basic or CCTV, medium |
| Golf / miniature golf grounds | Full nine-hole course of each type | Tees, cups, terrain, obstacles, score anchors and gear station | Basic |
| Fishing / hunting grounds | Shore fishing, wilderness hunting, funded submissions and wildlife | Accessible shore, habitats, trails, outfitter and safe access anchors | None outdoors; outfitter basic |
| Warehouse | Imports, storage, deliveries, employee automation and faction contracts | Receiving, grid storage, dispatch workstation | Both, medium |
| Union Hall | Membership, representative duties, agreements, disputes, collective-action coordination and treasury review | Notice board, membership desk, meeting room, representative office, social area | Alarm, basic |
| Mafia Social Club | Family contacts, social routines, legitimate commercial interests, assignments and authorized organizational management | Public-facing social room, private meeting room, office and storage | Both, medium |
| Government Headquarters | Treasury, receipts, recruitment, budget review, administrative assignments and election | Public records desk, administrative workstation, presidential office, meeting chamber | Both, medium |
| Military Base | Enlistment, command, barracks, training, armory and supply depot | Service desk, duty board, training anchors, wardrobe, equipment issue/return, storage | Both, high |
| Island Arrival Terminal | Scheduled Sunday Military intake and declared arrivals | Arrival marker, roster intake desk and funded delivery receipt | Both, medium |

Profiles are authoring defaults, not universal facts or security instructions. Existing gunstore, electronics counter, salon, residential units, faction premises and dealer locations remain required; assign each an appropriate function and security profile, including none for suitable private/low-risk locations. No cameras in private changing, sleeping or treatment spaces by default. Public facilities offer their existing [§4.19](#sec-4-19) and [§4.17](#sec-4-17) services without requiring the player to join a faction. Bank services implement [§4.6.2](#sec-4-6-2) teller opening, withdrawals and ATM access; no new account type or loan system. Pawn transactions use the appraisal and payout rules in [§4.6.6](#sec-4-6-6) and validate provenance and ownership under existing trade rules, with explicit price, buyer funds and canonical item transfer; no automatic clearing of stolen status. Casino and street gambling use the complete catalog, funded cash/chip settlement and dual GUI requirements in [§4.21](#sec-4-21). No real-money purchases, external gambling or credit. NPC jobs at all establishments share existing agreements, wage and schedule logic; one representative service task per type suffices, not a unique career tree for each.

<a id="sec-3-3"></a>
### 3.3. World Content

Paradiso contains the following facilities, residents, services and opportunities. Facilities use the shared world state; all listed current functions are playable.

<a id="sec-3-3-1"></a>
#### 3.3.1. Locations

| Location | Required function |
|---|---|
| Arrival square | Resident creation arrival, notices, contacts and player-skippable introduction. |
| Purchasable residence / pet home | Residential title transfer, safehouse marker, bed, wardrobe, locker and pet feeding anchor. |
| Residential building | Two rentable units, beds, wardrobes, furniture, private grid storage, safehouse and shared access. |
| General store | Real shopping, stock, employee work, wages, restocking, theft and workstation automation. |
| ATM | Pocket Cash↔Checking and Checking→opened Savings; balances, receipts and cash-capacity feedback; no account opening or Savings withdrawal. |
| Electronics counter (may share general store) | Finite stock of three phone models, purchase, safe activation and storage ([§4.15](#sec-4-15)). |
| Clothing/personal-care counter | Finite equipment stock, fitting room, salon and tattoo services. |
| Gunstore | All gun-class definitions, purchases, registered locker, modification and finish GUI. |
| City Police Station | Separate department per main city; cases, ranks, dispatch, evidence, varied authorized roster ([§4.19.8.1](#sec-4-19-8-1)): Paradise City 16, Scab City 12, Rockmore 9, Suerte 7; Regional Tactical Team drawn from those rosters. |
| County Sheriff Station | Separate county agency; Tropica five, Chabola four, Rocosa three, Paramo three (Sheriff, Undersheriff and Deputies), county records/custody coordination and finite 5+ star pursuit response under county caps in [§4.19.8.1.1](#sec-4-19-8-1-1). |
| Government Headquarters / Presidential Office / meeting chamber | Recruitment, four promotion milestones, election, administrative work, budget approvals and public records. |
| Military Base / barracks / armory / training grounds / supply depot | Enlistment, five ranks, readiness, funded routine duties, housing/storage, authorized issue and return, emergency assignments. |
| Island Arrival Terminal | Sunday 06:00 Military arrivals, declared equipment/funding intake and roster reconciliation. |
| County Jail | One per county; booking, sleep-through sentence, Tray Rush, Spin Cycle, Clean Sweep, escape and discharge. |
| Bank | Staffed teller 09:00–17:00, $50 Checking opening, Savings opening and withdrawal, deposits, transaction history, fee repayment, accessible 24-hour ATM and funded teller work. |
| Convenience Store / Grocery Store | Distinct service records, food/stock, shifts and management. |
| Jewelry Store / Pawn Shop | Accessories and finite used-goods trading. |
| Casino | Flagship and smaller transferable casino; ten playable configurations, cashier, employment and management ([§4.21](#sec-4-21)). |
| Street/private gambling stations | Shared game engines, distinct Street GUIs, social games and Italian Lottery under [§4.21](#sec-4-21). |
| Recreation venues | Basketball court, bowling alley, pool/darts lounge, nine-hole golf course, nine-hole miniature golf course, tennis court, cage arena, wrestling ring, fishing waters, hunting grounds, park and gym/club; [§4.22](#sec-4-22) and [§4.5.7](#sec-4-5-7). |
| Warehouse | Receiving, grid storage and delivery work. |
| Tattoo Parlor / Clothing Store | Paid appearance and garment services; fitting room. |
| State Prison | Separate custody destination, Tray Rush, Spin Cycle, Clean Sweep, active sentence, guards, escape and release. |
| Hospital / clinic | Recovery, doctors, nurses, EMT dispatch, $25 field treatment, supplies, medical employment and guarded holding fallback. |
| Restaurant / cafe / fast food | Staffed ordering, eight food products, physical consumption, tips, funded register encounters. |
| Union Hall | Recruitment, 5% eligible wage agreement, worker representation, five-tier progression, meetings, treasury and collective action. |
| Mafia Social Club | Recruitment, five-tier progression, family routines, legitimate business interests, illicit assignments and crew. |
| Commercial unit / supplier | Lease, player management, imports, hiring, warehouse grid and workstations. |
| Combat test spaces | Valid cover, obstructed muzzle cases, melee clearances, varied physique/rig and paired-action tests, ground recovery, multiple opponents, melee training, material impacts and destructible cover prop. |
| Three dealer locations | Six commodities, finite stock/funds, separate buying/selling minigames and market events. |

All [§4.20](#sec-4-20) facility types, including restaurant/fast-food and cafe service, are required in Paradiso; functions can share building shells with distinct facility identities. State Prison may be a separately loaded interior reached through a booking transition; no playable vehicle transport or geography beyond Paradiso is required. Access and streaming retain one authoritative island state.

<a id="sec-3-3-2"></a>
#### 3.3.2. Residents and Initial Population

New-game resident allocation and admission rules are specified in [§4.11](#sec-4-11). Include the ten founding Mafia residents, Union workers/leadership, medical staff, custody staff, landlords, employers, suppliers, dealers and visitors within the civilian allocation; no extra ambient or anonymous reinforcement population.

Use persistent seeded identities and funded starting balance sheets, inventories, equipment, homes/accommodation, relationships, qualifications, memberships, schedules and actual facilities for all residents. Important contacts and leaders have authored personality constraints; ordinary people use stable variation and all 19 temperaments appear at least once. The campaign pool may retain any number of compact historical IDs required by valid obligations and relationships; only 500 people can be admitted as living island inhabitants. Player creation consumes the reserved slot. New player resources remain $100 Pocket Cash, unopened Checking and Savings, underwear-only base appearance, one starter Pane Phone and no faction, employment, title or weapon.

Seed shared supplier capacity, civilian business payroll and public appropriations from an explicit scenario ledger scaled to the roster, not free purchases or hidden replenishment. At least 300 civilian/independent people remain living under autonomous operations in the full new scenario; a migrated save below that floor permits nonreducing operations and blocks further autonomous losses rather than creating residents or stopping ordinary life; civilian livelihoods, duty coverage and supply throughput must pass the seven-day stress scenario in [§7.2.7](#sec-7-2-7). Multiple functions can share an eligible resident only with feasible nonoverlapping schedules. World initialization occurs once; loading or opening a county does not reroll existing people or grant their starting assets again.

<a id="sec-4"></a>
## 4. Gameplay Systems and Mechanics

The following specifications are independent editing units. System-specific requirements, tables, interfaces and implementation contracts remain with the relevant system. Shared architecture is in [Section 6](#sec-6); integrated acceptance scenarios are in [Section 7](#sec-7).

<a id="sec-4-1"></a>
### 4.1. Character Creation and Appearance

> **Review note:** The validation scenario A01 in [§7.2.1](#sec-7-2-1) describes three name fields only. Confirm that this refers to identity fields and does not exclude the appearance selection screens specified below.

Character creation is tied to profiles.

| Field | Behavior |
|---|---|
| First name | Required; part of the resident’s legal identity. |
| Last name | Required; part of the resident’s legal identity. |
| Nickname | Required; preferred name used throughout ordinary gameplay, dialogue, contacts, messages and organization interactions. Formal records use first and last name and may record the nickname as an alias. |

Validate trimmed, nonempty names; allow duplicate names because a stable resident ID, not a name, identifies the character. Cancel creates no resident. Confirm initializes exactly one unaffiliated resident with no tattoos, no affiliation, real estate or firearms, and the starter device specified in [§4.15](#sec-4-15). There is a body, face, hair and facial hair selection screen but no tattoo, clothing, class or stat selection screens. Subsequent customization happens through in-world purchases and services.

Start near a notice board, ATM and rentable rooms, with $100 Pocket Cash, unopened Checking and Savings, one active starter Pane Phone ([§4.15](#sec-4-15)) and otherwise empty equipment slots. The character wears only the base underwear; no free starter garments or weapons are granted. An accessible clothing shop nearby is open at arrival, with a basic top, trousers and shoes each priced at $25 before tax, with five units of each starter SKU in stock. A player-skippable introduction teaches buying and equipping clothing, interaction, food, housing, cash work and opening Checking. The player may ignore it.

**Subspecifications:** [Equipment-driven character models](#sec-4-1-1) · [Mandatory appearance catalog and mask slot](#sec-4-1-2)

<a id="sec-4-1-1"></a>
#### 4.1.1. Equipment-driven character models

All player and NPC humanoid models must use the same equipment-driven appearance contract. The base body is rendered in non-removable underwear whenever no garments are equipped. Underwear is a base-model fallback, not a purchasable item or a hidden outfit. No baked-in outer clothing, automatic shoes or affiliation-based cosmetic overrides are allowed. Adapt inherited models into compatible base bodies and equipment meshes; a legacy model that cannot satisfy this contract must be reworked or excluded from the playable resident roster. Picked-up clothing enters carried inventory; it joins the wardrobe collection only after a valid acquisition and deposit. Individual carried garments can be equipped under [§4.3](#sec-4-3).

| Slot | Visual behavior |
|---|---|
| Headwear | Equipped hat or helmet; empty shows normal head/hair. |
| Eyewear | Equipped glasses; empty shows none. |
| Mask | Equipped compatible face covering; empty shows none. Face visibility derives from authored coverage. |
| Top | Equipped shirt or equivalent; empty shows base torso. |
| Outerwear | Compatible jacket or coat; empty shows underlying top or base body. |
| Bottom | Equipped trousers or shorts; empty shows base underwear. |
| Footwear | Equipped shoes; empty shows bare feet. |
| Accessories | Supported jewelry and other compatible attachments; empty shows none. |
| Personal phone | One active phone instance; concealed when stowed, rendered in hand during valid use ([§4.15](#sec-4-15)). |
| Handguns (2), long guns (2), carried gear | Existing loadout rules apply; concealed handguns are not rendered when stowed, long guns and visible carried equipment are attached to configured sockets. |

The authoritative equipment record maps slots to actual item instance IDs. Each visual item definition supplies its compatible rig, mesh/material variant, attachment or skinning data, layer rules and visibility masks. Render appearance as a derived projection of base body, paid grooming/tattoos and current equipment; no independent saved outfit mesh or cosmetic state may override equipment. Equipping, unequipping, confiscation, uniform issue/return and outfit application update the same record atomically. Empty slots never retain stale meshes. Hair and tattoo services remain persistent body attributes, not equipment slots. Incompatible combinations fail without changing inventory; use masking to avoid clipping while preserving the underlying body. First-person, third-person, NPC rendering, previews and save/load consume the same appearance resolver. Preview state is temporary and cannot grant ownership. Duty uniforms are real equipped items, not visual transformations. The shared rig and attachment pipeline supports all compatible definitions.

<a id="sec-4-1-2"></a>
#### 4.1.2. Mandatory appearance catalog and mask slot

Mask is a distinct equipment slot with canonical item IDs, meshes, layer/rig rules and face-coverage metadata. It is independent of Headwear and Eyewear; compatible combinations coexist. Preview, purchase, confiscation, uniform changes, wardrobe presets, NPC rendering and persistence use the shared equipment resolver. Masks affect observable face attributes only, never legal identity, existing confirmed obligations or actor permissions. Support equipping/removing masks using the existing safe equipment rules; no automatic changes during restraint or combat.

The character creation and salon asset catalog contains exactly these 16 initial hairstyles: Bald (default), Clipped Short, Combed Back, Combed Forward, Conservative Part, Corn Rows, Curly Short, Fade, Flat Top, Long and Straight, Long and Wavy, Medium Dreads, Messy, Pompadour, Ponytail, Small Afro. Facial hair has 16 initial options: Clean Shaven (default), 5 O'Clock Shadow, Balbo, Chevron, Chin Strap, Full Beard, Full Goatee, Handlebar Mustache, Hollywoodian, Horseshoe, Long Beard, Mutton Chops, Pencil Mustache, Short Goatee, Soul Patch, Trimmed Beard. Each has a distinct finished asset or explicit absence for the two defaults, stable definition ID, preview, supported rigs and authored color variants. Initial facial hair selection is part of appearance creation; subsequent changes are salon services under existing pricing rules. No separate stat bonuses. Validate all supported hair/headwear/mask/eyewear combinations for clipping and save/load. Use the same catalog for NPCs and players; authored NPCs may specify a preset.

<a id="sec-4-2"></a>
### 4.2. Property and Safehouses

Rent residential and commercial units, furnish them, store possessions and grant or revoke access. Paradiso initially offers two rentable rooms, one purchasable residential unit, one purchasable general commercial unit and an additional authored transferable casino lease scenario ([§4.21](#sec-4-21)). Every unit has stable ID, owner, tenant, lease due time, access list, furnishings, storage, lot category and bill schedule ([§4.6.6](#sec-4-6-6)). Enter/exit preserves identity, time, inventory, memberships, employment and legal status. No structural construction. Each habitable residence has bed, wardrobe, locker and valid sleeping/recovery anchor; spare sleeping anchors govern roommate capacity. Property bills apply to owned lots regardless of active safehouse designation.

The player may designate **one active safehouse** at a time, from an owned or currently leased residential unit that they can access. At its property-management interaction choose Set Safehouse or Clear Safehouse, and choose default death recovery destination: Hospital or Safehouse. A guest key or commercial lease is insufficient. Changing designation requires being present at the new home; changing preference does not move possessions. Safehouse designation persists across saves. It is not immunity from law, eviction, NPC access rules or outstanding cases. The spawn marker must be accessible and unblocked. If the lease expires, the unit is sold, access is revoked or the spawn fails validation, clear the designation for lost eligibility; suspend it for a temporarily blocked spawn and fall back to hospital. Pursuit- and custody-aware recovery ([§4.19.5](#sec-4-19-5)) takes precedence; no jail escape by dying. Apply identical death penalties at either destination, once per death event. After recovery, the character is not armed; owned guns remain in their registered locker until retrieved.

Rent creates recurring obligations under [§4.6.6](#sec-4-6-6). Show the next due date, grace deadline, unpaid amount and explicit payment action at the property manager and in Finances. On missed rent, notify the tenant; allow one in-game day grace, then terminate lease, remove access and transfer personal possessions to reclaim storage. Shared access does not transfer ownership. Lease termination cannot destroy or duplicate owned clothing, saved outfits or guns. Reclaim from landlord/storage clerk; locker ownership and storage references survive eviction. Safehouse bedroom, storage and wardrobe may share the inherited interior template.

<a id="sec-4-3"></a>
### 4.3. Wardrobe and Appearance Services

The wardrobe is a contextual interaction at an accessible home, with a full-character preview and ownership-filtered catalog. All owned clothes are registered in one resident wardrobe collection, accessible at any authorized personal wardrobe and designated store fitting room; no item duplication between homes. Physical instances retain one canonical storage/equipped location. An authorized wardrobe transfer is a ledgered move from collection to equipped state, not a second copy. A carried found garment is temporary until deposited at a wardrobe through a valid acquisition/ownership event; stolen property retains provenance and can be subject to confiscation.

| UI category | Required behavior |
|---|---|
| Outfits | Current look, ready-made presets using owned items, named custom outfits; save, equip, rename, overwrite, delete. |
| Tops and layers | Base top and compatible outerwear; hide unavailable combinations, explain conflicts. |
| Bottoms and footwear | Trousers/shorts and shoes; no mismatched rig variants. |
| Accessories | Headwear, eyewear, jewelry; remove independently; wear variants such as hood up/down only if asset supports it. |
| Appearance | Read-only hair/tattoo preview at wardrobe; visit salon/tattoo counter to purchase changes. |

Store outfits as references to owned garment IDs/variants and wear settings, not physical copies. Ten custom outfit slots per resident as a tunable initial limit. Saving a look requires a valid slot combination (empty slots, including an underwear-only preset, are permitted); equip atomically after ownership and compatibility checks; explicitly empty slots are unequipped. If an item is sold or confiscated, flag the saved outfit incomplete and allow repair; never create a replacement. Preview changes in a temporary state, confirm to equip, cancel restores prior look. Support direct quick-change to a saved outfit at the wardrobe. Clothing store fitting rooms preview store stock and owned items, allow explicit buy-and-equip, and save outfits composed entirely of owned items. Hairstyle, dye and tattoo service previews do not mutate the character until payment. Tattoos persist across outfits and death. Duty uniforms are actual issued items, not transferable wardrobe entitlements; return them or revoke authorized-use status when the issuing agreement ends. Possessing a stolen uniform never grants authority.

No changing full outfits from a global menu, while restrained, in combat or without a wardrobe/fitting room. Carried bags can contain garments under [§4.14](#sec-4-14). Individual carried garments may be equipped through TAB while safe and unrestrained; applying a complete saved wardrobe outfit still requires a wardrobe or fitting room. Bags do not grant remote access to the wardrobe collection. Bicycle and vehicle storage are later work. Clothing affects visible identity and duty uniform checks; it never clears actual criminal cases. Use the shared equipment-driven appearance resolver ([§4.1.1](#sec-4-1-1)). Save base body/grooming attributes, authoritative equipment slots, collection, preset references (including empty slots), temporary-item provenance and safehouse preference.

**Subspecifications:** [Required uniform and outfit assets](#sec-4-3-1)

<a id="sec-4-3-1"></a>
#### 4.3.1. Required uniform and outfit assets

Add Pinstripe Outfit (civilian purchasable coordinated garment preset), Police Uniform (department-specific duty clothing), Regional Tactical Uniform (island Regional Tactical Team specialist clothing/protective equipment), and Military Uniform (olive service clothing with separately issued protective equipment, [§4.7.10](#sec-4-7-10)). Each is assembled from canonical equipped garment instances; no cosmetic-only rank transform. Pinstripe includes jacket, trousers and compatible shirt; shoes are sold separately. Police and Regional Tactical variants share compatible rigs, with slightly different department colors, patches and identifiers. Paradise City uses navy police clothing and dark charcoal Regional Tactical clothing; other departments use distinct muted color/patch palettes. Rank insignia derives from authorized issued item variant and rank, while duty authority remains permission-based; possession, theft or wearing a uniform does not grant rank. Regional Tactical armor is a real protective item with condition and coverage, not intrinsic to clothing. Issue/return and confiscation use existing inventory/equipment rules; uniform presets can be applied only at permitted wardrobes. NPCs and player use the same asset pipeline.

<a id="sec-4-4"></a>
### 4.4. Needs and Food

Residents have hunger, sleep/rest and fatigue. Hunger is satisfied through actual food consumption; sleep restores rest and fatigue; work and exertion accumulate fatigue. Avoid three redundant meters: sleep/rest represents the need for sleep over time, while fatigue represents short-term exertion. Prolonged neglect affects capability, mood or schedules rather than immediately killing the player. Initial values: hunger, sleep need and fatigue each range from 0 (none) to 100 (maximum), start at 0, and rise by 1.5625, 1.25 and 0.625 per normal-equivalent active minute respectively; strenuous movement adds 1 fatigue per 10 action seconds. At 75 hunger or fatigue, stamina recovery is multiplied by 0.75; at 75 sleep need, stamina recovery is multiplied by 0.75 independently. Eating removes the product’s configured hunger value ([§4.4.1](#sec-4-4-1)): Apple/Coffee 5, Empanada 10, Sandwich 15, bowls and meal combos 25; sleeping removes 25 sleep need and 25 fatigue per in-game hour, clamped at zero. Apply no automatic death from neglect. Sleep advances the world under [§6.2.1](#sec-6-2-1).

NPCs have personalities, personal ambitions, needs and schedules. Their activities include working, shopping, resting, socializing and pursuing goals. Needs affect their decisions; they must not teleport money or food into inventory whenever offscreen. A simplified offscreen simulation is acceptable provided it preserves the same economic and state outcomes.

**Subspecifications:** [Restaurant, cafe and fast-food service](#sec-4-4-1)

<a id="sec-4-4-1"></a>
#### 4.4.1. Restaurant, cafe and fast-food service

At a staffed counter, F directly opens Order; holstered KLASP targeting exposes Order, Greet and Tip ($10). Greet is world-active and free; Tip transfers actual Pocket Cash to the clerk once per confirmed action, not a purchase or guaranteed relationship gain. Armed focus exposes a Hold Up Register action when applicable; the clerk's reaction and incident reporting use NPC intent, perception and law. The resulting cash is actual register inventory; location-specific daily sales and opening float determine availability. Target stocked register range $100–$3,000, but an empty or underfunded till yields only its actual contents (including zero); no guaranteed minimum, cash minting or automatic payout. Transfer uses KLASP physical handover and carried-cash capacity rules; any remainder stays at source. 

The Order screen is an original traditional fast-food menu board: category tabs, item image/name, price, effects, stock availability, selected item and explicit purchase confirmation. Keyboard/controller navigation and accessible text accompany the visual menu. Keep world time active during ordering; damage, threats, clerk departure or closure cancel uncommitted orders. Confirm displays the final tax-inclusive total and allows Pocket Cash or Checking; checks selected funds, stock, service availability and hand capacity; debit once and equip the purchased physical food in hand at handover. If hands cannot receive it, ask the player to free them or cancel without charge. Items placed on shelves, tables and stands may be purchased or taken through KLASP, with ownership/provenance and observed theft rules. Purchase changes ownership; merely taking unpaid owned food creates the applicable incident.

| Product | Price | Required benefit | Initial recovery / timed buff |
|---|---:|---|---|
| Apple | $1 | Small Health recovery | +5 HP |
| Coffee | $5 | Stamina and Focus recovery/buff | +15 Stamina, +10 unlocked Focus; recovery modifiers |
| Empanada | $5 | Health recovery | +15 HP |
| Sandwich | $5 | Health recovery | +20 HP |
| Big Bowl | $9 | Health recovery only | +30 HP |
| Vegan Big Bowl | $11 | Health, Stamina and Focus buffs | +30 HP, +20 Stamina, +15 unlocked Focus; timed modifiers |
| Taco Meal | $12 | Health, Stamina and Stealth buffs; taco and drink | +35 HP, +25 Stamina; timed Health/Stamina/Stealth modifiers |
| Burger Meal | $14 | Health, Stamina and Focus buffs | +40 HP, +30 Stamina, +20 unlocked Focus; timed modifiers |

Initial configuration: normalize resources to 100; timed buffs last 120 active gameplay seconds and improve relevant recovery or resistance by 10% (Stealth reduces ordinary movement noise by 10%, not invisibility or deletion of evidence). Health buff improves future ordinary healing, not maximum HP or automatic regeneration. Focus benefit is inactive before the existing Combat Focus unlock and cannot unlock it. Same-channel effects refresh duration using the stronger magnitude rather than stacking; no offline or paused depletion. Hunger reduction is Apple 5, Coffee 5, Empanada 10, Sandwich 15, Big Bowl 25, Vegan Big Bowl 25, Taco Meal 25 and Burger Meal 25. These values prevent a $1 apple from substituting for a full meal; benefits commit only on complete consumption. Food never clears serious injuries. Combo meal is one purchased parent item with finite constituent portions; all required portions must finish before any listed recovery/buff applies.

Held food is a canonical inventory/equipment instance with remaining consumption progress. LMB/RT consumes the held food instead of attacking; RMB while food held and an explicit throw intent allows an ordinary non-explosive prop throw (working G/Y), F contextual Drop when no higher eligible direct action, or inventory Drop. Throw/drop transfers the same instance into the world, no benefit, and preserves unfinished portions. No automatic weapon draw from consuming food; selecting a weapon first stows food if capacity permits, otherwise requires drop/cancel. Consumption may use multiple bites/sips; interruption persists progress but grants no recovery or buff until full completion. Completion atomically consumes the item, applies effects once and frees hands; no reload duplication. Each meal produces one noninteractive discarded packaging prop on completion; remove it after 30 action seconds. It has no inventory value. Food impact has ordinary low-impact prop behavior; no explosive or combat buff exploit. NPCs use the same food stock, consumption and needs rules.

<a id="sec-4-5"></a>
### 4.5. Relationships and Personal Life

Every resident has independent personal relationships, preferences, history, commitments and social opportunities. Social life is optional for the player, but residents pursue it independently. The player controls one resident; no household-member control, mandatory social meters or forced dialogue. A conversation can lead naturally into an invitation, job referral, favor or authored encounter without changing interaction mode. Physical presence, reactions, interruptions and shared activities communicate the state before interface indicators do.

**Subspecifications:** [Directional relationship records and status](#sec-4-5-1) · [Preferences, compatibility and discovered identity](#sec-4-5-2) · [Conversation and social actions](#sec-4-5-3) · [Attraction, romance and commitment](#sec-4-5-4) · [Memories, emotion and conflict](#sec-4-5-5) · [Social information, circles and reciprocal favors](#sec-4-5-6) · [Social activities, outings and recreation](#sec-4-5-7) · [NPC social initiative and independent life](#sec-4-5-8) · [Aspirations and personal motivations](#sec-4-5-9) · [Household boundaries and pets](#sec-4-5-10)

<a id="sec-4-5-1"></a>
#### 4.5.1. Directional relationship records and status

Store a sparse relationship edge for each ordered pair of known residents, keyed by stable resident IDs. Retain affinity −100 to +100, initially 0, as the canonical numerical relationship measure for all existing gates, trade discounts and faction interactions. Keep a separate directional familiarity score 0–100 (initial 0), short-term conversation context, discovered preferences, meaningful memory references and explicit mutual agreements. Do not treat personal affinity as faction approval, legal evidence, authority, consent or a shared bank account. Attraction is a separate directional compatibility calculation, not a replacement affinity score. Unknown residents have no edge until a credible encounter or introduction. An introduction adds 10 familiarity in each participating direction; a completed substantive exchange adds 3, once per pair per world hour, and a completed shared activity adds 5. Clamp values; deduplicate by outcome ID. An accepted greeting alone grants no affinity.

| Affinity / condition | Personal label |
|---|---|
| No recognized identity | Stranger |
| Recognized identity, otherwise no qualifying label | Acquaintance |
| Both directions ≥15 | Casual Friend |
| Both directions ≥25 | Friend |
| Both directions ≥50 | Close Friend |
| Both directions ≥80 and familiarity ≥60 in both directions | Best Friend |
| Direction ≤−10 | Disliked |
| Direction ≤−25 | Rival |
| Direction ≤−60 | Enemy |

Use the highest applicable personal label per observer; negative directional labels may differ. Persist contextual labels separately: neighbor, coworker, employer, business associate, mentor, confidant, roommate, former friend, partner, former partner, spouse or separated spouse where the corresponding agreement or history exists. Mentor/confidant require mutual acceptance and both affinities ≥40/≥50 respectively. Former friend records the first crossing below the mutual friend threshold after friendship; do not erase history on reconciliation. Contextual labels do not grant access or power. Show only discovered relationships; an NPC's private assessments are not disclosed.

| Committed event | Affinity change in affected direction |
|---|---:|
| Mutually enjoyed substantive conversation | +2 |
| Completed shared activity | +5 |
| Fulfilled requested favor | +10 |
| Accepted meaningful gift | +3 (maximum once per giver/recipient per day) |
| Accepted apology for a specific grievance | +5 (once per grievance) |
| Deliberate insult acknowledged by recipient | −3 |
| Unexcused missed accepted appointment | −5 |
| Confirmed betrayal or serious broken promise | −20 |

An activity participant evaluates its own experience; a refused or interrupted interaction gives no positive outcome. One primary affinity delta per pair per root outcome; select the largest magnitude applicable delta, with negative taking precedence on ties. Independent subsequent events remain independent. Cap positive conversation affinity at +6 per pair per world day and positive shared-activity affinity at +10 per pair per day; do not cap material favor, apology or betrayal outcomes except their event deduplication. No relationship gain from buying merchandise, gambling settlement, repeated greetings or compulsory duty alone. A favor may contain a shared activity but cannot double-pay the same social outcome.

Every day at 00:00 evaluate inactivity once. For nonnegative affinity, move toward zero by 2 for casual acquaintances after three days without meaningful contact, 1 for friends after seven days, and 1 every third day for close/best friends after fourteen days. Multiply inactivity grace by 2 for independent social preference, 1 for balanced, and 0.5 for frequent-contact preference (round up whole days). Active mutual commitments and ongoing shared work/home interactions satisfy maintenance through real exchanges, not merely co-location. Negative affinity does not passively become friendship: move toward zero by 1 every seven days after fourteen quiet days only if there is no unresolved significant grievance. Familiarity decays by 1 per seven days after fourteen days without contact, floor 10 after introduction. Preserve memories and agreements; relationship decay cannot silently dissolve a partnership, lease or employment. Reevaluate thresholds on committed events and daily maintenance, never per frame.

<a id="sec-4-5-2"></a>
#### 4.5.2. Preferences, compatibility and discovered identity

Each resident has a stable preference record, independent of the 19 core temperaments: eight topic preferences (work, money/business, community, arts/music, sport, food, fashion, leisure), four lifestyle preferences (quiet/social, routine/spontaneous, indoor/outdoor, frugal/luxury), four value preferences (loyalty, reliability, independence, generosity) and activity interests. Topic/activity scores are integers −2 to +2; lifestyle axes −2 to +2; value importance 0–4. Authored residents specify values; ordinary residents sample uniformly from eligible values once by resident seed, with at least two liked and two disliked topics (stable ordered reassignment if necessary). Contact cadence is independently sampled from independent/balanced/frequent at weights 25/50/25. Each resident has two preferred and two disliked supported activities, with no overlap. Preferences remain stable; a completed major authored event may change one preference by one point with provenance, never reroll the profile. Player chooses interests through activities and optional self-description, not a creation stat screen. Record self-declared player preferences, default neutral, with no NPC omniscience.

Learn name by introduction, occupation by observation or disclosure, topic preference by an explicit response/disclosure, and relationship/availability by voluntary disclosure or relevant witnessed conduct. Contacts displays known name, photo where available, known occupation, discovered interests, personal/context labels, last contact and accepted plans. Qualitative descriptions (distant, friendly, close, strained) reflect the player's known interactions, not hidden NPC affinity. Optional accessibility detail shows only the player's own directed affinity and known facts, not private reciprocal scores, attraction, schedule or secrets. Unknown fields remain unknown. Public context and a resident's visible reaction remain available without a phone.

<a id="sec-4-5-3"></a>
#### 4.5.3. Conversation and social actions

Use KLASP's existing real-time focus and direct input ([§4.13](#sec-4-13)). Greet and Antagonize remain immediately accessible. After acknowledgment, Talk exposes up to four context-selected intents, with category switching among Friendly, Humorous, Personal, Romantic, Business and Hostile; Leave/Defuse remain available when relevant. Select stable eligible action IDs by context priority, then ID; do not reroll menus on reopen. Examples: ask about day, discuss known topic, joke, compliment, ask about interests, share known news, apologize, offer help, invite, ask about relationship, flirt, ask for introduction, discuss work, confront. Show at most four choices plus navigation/back at once. Each normal exchange uses 2–6 action seconds (default 4), 2-second response cooldown, and the existing personal-space, awareness, armed-threat and escalation rules. A single acknowledgment can occur while walking; sustained exchange requires ≤2 meters, audible contact and participant willingness. No automatic freezing of world, time, or NPC obligations.

Maintain encounter context −1 to +1, initially 0, with friendly/awkward/tense response projections. Accepted compatible intent +.20; neutral +.05; unwelcome −.25; insult −.35; accepted apology +.25. Move toward 0 by .05 per quiet action second after 10 seconds; close after 30 seconds without meaningful exchange, departure, threat or incompatible task. Context at ≥.4 is warm, ≤−.4 tense, otherwise neutral. Repeat same intent/topic within one world hour applies no affinity and context benefit after its first accepted use; repeated unwanted contact follows [§4.10.10](#sec-4-10-10). A substantive conversation requires at least three mutually accepted distinct exchanges in one encounter; grant its delta only once per world hour.

For discretionary response calculate `U = .35 + .003 × recipientAffinity + .20 × context + .10 × topicPreference + .15 × socialDrive − .25 × irritation − .30 × residualStress − .25 × taskUrgency`, using the recipient's own state, topic preference −2..2, task urgency 0 for free time, .5 flexible task, 1 for due task. Clamp to [0,1]. U≥.60 accepts, .35–<.60 acknowledges briefly or declines with context, below .35 declines/withdraws. Existing threat, access, capacity, consent and task constraints override utility. For no topic use 0. Authored eligible response variants reflect tone, prior known events and current activity; use the existing last-three-line avoidance. Do not grant automatic acceptance from a high score. A resident can explicitly decline or end a sustained interaction; no repeated invitation to the same activity/person for 24 world hours after refusal. Non-player interactions use the same rules.

<a id="sec-4-5-4"></a>
#### 4.5.4. Attraction, romance and commitment

Romantic eligibility is directional and based on adult resident orientation and preferences, observed presentation, compatibility and willingness. Store orientation as eligible gender preference set, including none; authored residents specify it, ordinary residents use saved weighted selection (60% other-gender, 10% same-gender, 25% more than one gender, 5% none, with authored overrides). Player may optionally declare or leave preferences unspecified; this never forces attraction, orientation or an autonomous player action. A resident has two liked and two disliked observable preference tags selected without overlap from grooming, clothing style, conversation style, leisure interests, reliability and generosity. A tag may be evaluated only from observed conduct or disclosed information; unknown is neutral. Do not use wealth, faction, rank, or appearance as automatic romantic entitlement.

Compute directional chemistry 0–100 for eligible targets as clamp(40 + 5 × likedMatches − 7 × dislikedMatches + 3 × sharedLikedTopics + 2 × matchingLifestyleAxes − 3 × opposingLifestyleAxes + floor(affinity/5),0,100); count at most two matches of each preference kind, three shared topics and four lifestyle axes. Ineligible or explicitly declined targets cannot progress; displayed attraction is qualitative and based on expressed interest. A flirt requires familiarity ≥10, chemistry ≥40, context ≥0, affinity ≥10 and recipient willingness; rejected flirt applies no romance gain and a one-day cooldown. Mutual interest requires both chemistry ≥45 and accepted reciprocal expression. Dates require both affinity ≥25, chemistry ≥45, explicit mutual invitation acceptance and a feasible funded plan. Partner commitment requires both affinity ≥60, chemistry ≥50, at least two completed dates on distinct days and explicit acceptance. Engagement requires partnership for at least seven days, both affinity ≥75, three completed dates since partnership and explicit acceptance. Marriage requires engagement for at least three days, both affinity ≥75, explicit acceptance at the public administrative counter during operating hours; fee $50 from one explicitly selected payer using Pocket Cash or Checking, tax-exempt, credited to civic service. Marriage alone grants no title, account, item access or automatic cohabitation. Household simulation remains limited to existing roommate/access agreements. Mutually agreed exclusive or nonexclusive commitment boundaries are recorded at partnership; default exclusive, changes require both parties' explicit acceptance. Neither attraction nor relationship state ever substitutes for consent. Each party may independently end a relationship; record former partner/spouse and reason, release future romantic plans, retain property access until changed via its own agreement. Separation/marriage dissolution at the same counter costs $0, no asset redistribution or generational family simulation. Reconciliation requires both affinity ≥40, resolved or acknowledged material grievances, two distinct positive shared activities after separation and new explicit consent; restore only newly accepted status, never former privileges. No autonomous player decisions.

<a id="sec-4-5-5"></a>
#### 4.5.5. Memories, emotion and conflict

Extend [§4.10.11](#sec-4-10-11) meaningful memories with event category, personal subject, source lineage, valence −1..1, importance 0..1, world timestamp, emotional intensity 0..1 and linked agreement/relationship. Defaults: introduction .3, friendship milestone .5, date .5, gift .3, fulfilled favor .6, breakup .8, betrayal .9, witnessed serious harm 1. Initial intensity = importance; positive/negative valence reflects that resident's actual experience. Daily intensity moves toward zero by .05 for positive events, .025 for negative events, floor .10 for important ≥.8 events until acknowledged/reconciled; reconciled memories reduce intensity by .30 once. Memory history remains, subject to existing 64 unprotected summary limit and compaction. Never delete authoritative agreements or evidence. Record milestone on first transition per relevant agreement; anniversaries are 30 world days from commitment and may generate optional invitations once per cycle. Recall only known material events appropriate to context; no fabricated shared history.

Jealousy is a situational response from credible observed or reported violations of an actual agreed boundary, or perceived romantic competition; a report is not confirmation. Known breach creates grievance +.30 and betrayal affinity delta once when confirmed, with existing anger/stress triggers; uncertain report creates suspicion +.15 and a possible clarification objective, no confirmed betrayal delta. Personal jealousy can lead to a question, withdrawal, confrontation or breakup, not guaranteed violence. Apology refers to a specific event; recipient can refuse. Accepted apology reduces linked grievance by .20 and intensity by .30; mark resolved only with accepted reconciliation or fulfillment of agreed remedy. Existing motivation decay governs transient feelings; durable history, ongoing agreements and affinity remain independent.

<a id="sec-4-5-6"></a>
#### 4.5.6. Social information, circles and reciprocal favors

Rumor, testimony, personal disclosure and verified observation remain separate Knowledge records ([§6.3.5](#sec-6-3-5)). A resident may voluntarily communicate one known socially relevant event per pair per world day, selected by importance then recency and ID; trust/affinity ≥25 or shared task/context is required, unless authored public announcement. Source confidence: firsthand observed 1.0, firsthand self-report .8, forwarded account original confidence ×.75 per hop, minimum transmissible .25, maximum three hops. Forwarding preserves root event and source chain; repeated reports from same lineage do not increase confidence. Discretion: private disclosure marked confidential may be shared only with explicit permission, or deliberate breach recorded as such; resident reliability value ≥3 rejects ordinary disclosure, unless explicit conflicting authored goal. Belief changes require confidence ≥.5 and no stronger contradictory known source; rumors cannot establish legal guilt, confirmed identity or confirmed betrayal. A believed unfavorable report may reduce affinity by 2 once per root/day, maximum 5 per root over its life; retraction restores only that root's applied rumor delta once. No automatic broadcast or global reputation. Public standing is a derived qualitative projection of known interpersonal labels and credible public events, not another authority score.

Informal circles form from actual repeated shared activities, households, workplaces or interest venues. Create a circle when three or more residents share two completed activities within seven days and each has at least one positive connection in the group; max eight participants per circle, three circles per resident. Evaluate daily; membership requires willing participation, may be declined or left; dissolve after fourteen days with fewer than three active participants or no shared activity. Authored circles may begin with documented preexisting history. Circles are not factions, ranks, budgets or command permissions. An introduction requires the introducer to know both parties and their willingness; link known identity only after the introduction. No transfer of trust by association.

A favor/appointment has stable ID, requester, recipient, objective, time/place, resources, due time, acceptance, cancellation and outcome. Up to three active discretionary favors per resident; default expiry two world days, invitation response expiry six world hours. NPCs may request an errand, introduction, company, emotional support, practical help or gift; referral opens a real eligibility check, not guaranteed employment. Temporary guest access requires owner/tenant authority, ends after six world hours unless explicitly extended; not tenancy or safehouse rights. Gifts move actual items/cash under existing transfer rules; default requested gift value $5–$25, never compulsory. No lending/credit mechanic. Favor acceptance uses conversation utility plus .10 if affinity ≥40, minus .20 if an unresolved broken commitment exists; require U≥.60 and feasible time, access, resources and consent. No guaranteed reward; a funded reward is agreed before acceptance and settled by actual payer. Failure records cause; justified cancellation (danger, illness, duty interruption) has no missed-appointment penalty, unexcused no-show applies [§4.5.1](#sec-4-5-1). No repeat farming by renegotiating same obligation.

<a id="sec-4-5-7"></a>
#### 4.5.7. Social activities, outings and recreation

Activities are playable physical engagements, not a menu that instantly exchanges money for affinity. Invitations name venue, start time and cost before consent. Default lead time one world hour, arrival window ±15 world minutes, ordinary outing reservation maximum two world hours; scored activities reserve through their action-time cap under [§4.22](#sec-4-22). Allow cancellation, rescheduling once and actual travel. Participants pay their own disclosed costs unless host explicitly funds them. No teleportation. NPCs participate autonomously with equivalent resource, score and outcome resolution. Completed enjoyable ordinary outings need at least half their stated duration; scored recreation uses its completion contract. At least two willing participants are required for social benefit; solo recreation satisfies the appropriate motivation without affinity.

| Activity | Capacity / fee | Rules and completion |
|---|---|---|
| Walk / park visit | 2–4, $0 | 30 world minutes, accessible route and optional conversation. |
| Cafe / meal | 2–4, actual ordered food cost | 30 world minutes; each participant consumes their own funded item. |
| Home visit / gathering | 2–6, $0 entry | 60 world minutes, host access and seating; food/gifts separate. |
| Shopping / browsing | 2–4, $0 entry | 30 world minutes; purchases individually confirmed. |
| Exercise / dancing | 1–4, $5 gym or club entry | 30 world minutes, interactive timed rhythm or movement sequence, 10 valid input cycles. |
| Casino and private gambling | Game-specific seats and stakes; free social Dominoes supported | Complete rules, NPC participation, dual GUI, funding and interruption under [§4.21](#sec-4-21). |
| Sports and outdoor recreation | All eleven activities | Complete playable catalog, fees, hours, equipment, rules and interruption in [§4.22](#sec-4-22). |

Ordinary activity fees are lawful retail taxed at 3%; gambling uses [§4.21](#sec-4-21). Park hours 07:00–20:00, gym 06:00–22:00, club 12:00–02:00; cafe/retail/casino use existing hours. Sports venue hours and settlement follow §4.22 exclusively. No double-counted social outcome, payment or reward.

<a id="sec-4-5-8"></a>
#### 4.5.8. NPC social initiative and independent life

On the existing hourly world review, choose at most one discretionary social plan per resident per world day, from feasible known contacts, interests and nearby venues. Candidate priority = .35×socialDrive + .20×max(affinity,0)/100 + .15×activityInterestNormalized + .15×goalMatch + .15×availability, each normalized [0,1]. Choose highest ≥.45, stable ID ties; invitations only if existing task/reservation allows travel and no unanswered plan with same recipient. Important authored tasks, lawful duty and protected continuity override. A resident may independently greet, invite, text, call, visit, offer help, date, decline, cancel, break up or reconcile using the same outcome rules. Limit unsolicited player-directed invitations to three per world day globally (urgent mission/service messages excluded), queue by utility then ID, expire naturally. No forced acceptance or interruption of active player input. Show relevant plans and reply choices in Contacts/Messages, not a new application.

NPC–NPC relationships evolve while offscreen using real co-location, feasible travel and schedule, known contact, consent, costs, saved seeded action outcomes and equivalent chronological timing ([§4.10.13](#sec-4-10-13)). Evaluate at most one major life transition per resident per seven world days: commitment, engagement, marriage, breakup, relocation or change of employment; routine conversations and favors are not major transitions. NPCs may change jobs/housing only via actual available funded agreements and permissions, not fabricated transfers; current protected mission participants defer conflicting major changes. No automatic birth, aging, household management, inheritance or player-family management. Save pending plans, active reservations, outcomes and knowledge; stream-in never replays actions. NPCs have lives independent of the player and do not become idle solely because no mission is active.

<a id="sec-4-5-9"></a>
#### 4.5.9. Aspirations and personal motivations

Retain hunger, sleep/rest and fatigue exactly as [§4.4](#sec-4-4); no hygiene, entertainment, social fulfillment or household-management needs meters. Keep the existing 14 NPC channels ([§4.10.7](#sec-4-10-7)) and extend them with four additional motivations defined there. Aspirations are goals, not needs or character classes: each NPC has one long-term ambition (own home, build savings, close friendships, partnership, career advancement, successful business, community involvement, mastery of recreation, peaceful life) and up to three contextual desires, with one current priority. Authored ambition takes precedence; ordinary NPC selects eligible weighted by preferences and seeded ID, stable ties. Initial targets: home title, $1,000 Savings, two close friends, mutual partner, next career tier, one positive-profit business day, three completed community favors, ten completed recreation sessions, or seven world days without personal conflict. Evaluate daily; completed goal retained in history, next eligible goal selected after seven days; blocked goals may be replaced after seven consecutive days of infeasibility, preserve history. Contextual desires: meet friend, finish favor, play preferred game, buy desired item within budget, resolve grievance, rest/eat when needed; default expiry one world day. Fears are goal-specific avoidance weights (loss of job, betrayal, eviction, injury, isolation), default .25, significant related memory adds .15 up to 1, decay .05/day absent new event; feed feasible utility, never duplicate threat/fear service or force player input. Player may pin up to three optional goals in Character, with no autonomous action or invented reward. Achievement feedback comes from actual world outcomes; no aspiration currency or mandatory upkeep.

<a id="sec-4-5-10"></a>
#### 4.5.10. Household boundaries and pets

Retain existing simple roommate agreement: both affinities ≥40, valid residential access, capacity and explicit mutual consent. Agreement grants named access only, not shared ownership, shared account or NPC control. Current residences support one invited roommate in addition to owner/tenant where a spare sleeping anchor exists; no automatic spouse move-in, family/child simulation or household chore management. A partner/spouse may visit under ordinary guest access. Future household expansion can allow willing roommates and spouses to reside at safehouses using independent autonomous schedules and negotiated access; no player management of another resident's needs. No implementation of expanded household mechanics is implied by romantic commitment.

One adoptable pet per resident: stable ID, owner, home, hunger 0–100 initial 0 and bond 0–100 initial 0. Hunger rises 10 per world hour; feeding consumes one actual food item and reduces hunger by 40; first feeding per world day adds 5 bond. Adoption costs $50 Pocket Cash to existing owner, atomic tax-exempt ownership transfer; one active owned pet per resident. Pet follows within authorized home, uses bed/feeding anchor, seeks anchor at hunger ≥80; no automatic death. Persist ownership, hunger, bond and task. If home access is lost, move pet to authorized reclaim care with existing owner ID until a new eligible home is assigned; no duplication or abandonment reset. No breeding or animal combat.

<a id="sec-4-6"></a>
### 4.6. Economy, Money, Banking and Business

**Subspecifications:** [Economic model](#sec-4-6-1) · [Player money system](#sec-4-6-2) · [Businesses and employment](#sec-4-6-3) · [A living-cost economy and customization market](#sec-4-6-4) · [Taxation, government finance and public payroll](#sec-4-6-5) · [Financial obligations, property costs, appraisal and reporting](#sec-4-6-6) · [Banking and Finance Engineering Integration](#sec-4-6-7)

<a id="sec-4-6-1"></a>
#### 4.6.1. Economic model

Use a strict local inventory and payment simulation. All four factions and the Military depend on this same economic substrate: legitimate employment and commerce generate taxable receipts, public appropriations support lawful service, and legitimate family-owned businesses employ and transact with the same residents and workers. No faction receives a separate artificial economy. Goods have identifiable owners, quantities and locations. A store sells actual inventory; wages are funded by an employer; theft transfers or destroys actual assets. A shop with no stock cannot sell more simply because its dialogue offers an item. No hidden replenishment or cash creation should occur in normal play.

The island is an open economy. Explicit outside imports replenish supplies and can introduce money through declared external income, such as outside contracts or funded public payroll. Imports specify a source, destination, quantity, cost and delivery event. The initial game may use a simple scheduled delivery or import ledger instead of a complete shipping simulation. Starter funds and test resets are explicit initial funding sources, not runtime loopholes.

**Required economic model:** Model one shop supplier, a government treasury, tax collection, departmental appropriations and funded public payroll. Local taxes contribute directly to government operating funds; explicit external government appropriations cover the essential-service funding gap ([§4.6.5](#sec-4-6-5)). If a buyer cannot pay, a purchase fails without moving stock. If an employer cannot pay wages, record unpaid wages and notify the worker instead of inventing money. Account for operating costs and sales in a small business ledger.

<a id="sec-4-6-2"></a>
#### 4.6.2. Player money system

All balances, prices, liabilities and monetary quantities are nonnegative whole game dollars, stored as signed 64-bit integers; signed ledger deltas and realized profit/loss also use integer dollars with checked arithmetic. One dollar is the smallest currency unit. No cents or fractional monetary storage, display, carry, account or price is permitted. For nonnegative rational amounts define R(n/d) = floor((2n+d)/(2d)), with integer numerator n and positive denominator d; use checked wide intermediate arithmetic. For signed adjustments apply R to the magnitude then restore the sign. Calculate once at the specified transaction boundary; never use binary floating point for money. Rates are integer percentages or basis points, not balances. All UI money uses $ plus integer digits and grouping separators. The three financial views serve distinct purposes. Pocket Cash is a derived total of physical currency items; Checking and Savings are ledger accounts, not items.

| Account | Function | Limit / access | Death or formal arrest |
|---|---|---|---|
| Pocket Cash | Sum of accessible carried currency items | Hard maximum **$10,000** | Entire balance lost permanently |
| Checking | Main spendable bank account; initially unopened; $50 cash opening fee at staffed teller | No gameplay balance cap or progression gate once opened; checked integer limit only | Protected except for applicable assessed fees and expressly authorized legal payments |
| Savings | Protected long-term reserve; opened once at a bank teller | No gameplay balance cap; initial $500 transfer from Checking; no minimum ongoing balance | Protected from death, arrest, ordinary fees, fines and automatic debits |

**Income routing.** Each employment agreement or funded reward declares its settlement route at acceptance. Scheduled wages, public payroll and formal business distributions default to Checking; independent cash errands, informal rewards, illicit assignments and physical loot use Pocket Cash. The route does not change with amount, tax status or receiving balance. Lawful cash wages remain taxable. No automatic overflow or account substitution. A resident without opened Checking may accept cash-settled work and earn lawful cash wages; an agreement requiring Checking may be accepted only after opening it. Existing bank-routed claims remain funded at source until the named account is opened, never silently rerouted. At least one independent $55 cash errand and a repeatable $60 gross cash service task are available from the arrival notice board between 08:00–20:00, without bank account or faction prerequisites; employer funds and ordinary 6% tax apply to paid employment. The errand is a nonemployment assignment; complete one per world day, actual delivery/task and funded requester required. Cash service task lasts 9.6 normal active minutes, one per world day.

**Payment routing by transaction purpose.** The authoritative transaction class, not its dollar amount, defines eligible sources and destinations. There is no price-based payment threshold. Confirm shows the final total, allowed methods and available funds before commitment.

| Transaction class | Required payment method |
|---|---|
| Lawful retail goods and services (including food, clothing, equipment, licensed weapons, phones and appearance services) | Buyer chooses Pocket Cash or Checking for the entire final total; merchant receives corresponding funded cash or bank credit. |
| Lawful pawn shop purchase or sale | Buyer chooses cash or bank settlement; a resident selling to the shop chooses a funded payout method before confirmation. |
| Informal/private hand-to-hand trade, cash gifts, tips, illicit commerce and illicit assignments | Physical Pocket Cash only; both sides must have actual funds or capacity as applicable. No Checking settlement. |
| Real-estate title purchase/sale | Checking-to-Checking only, including authorized entity bank accounts. |
| Personal rent/lease, property Bills and authorized repairs | Pocket Cash or opened Checking, selected explicitly; business obligations use entity funds. |
| Public recovery/arrest fees, assessed fines and damage obligations | Checking only; no direct Savings debit. |
| Gambling stakes, payouts, chip exchange and gaming fees | Pocket Cash only, directly or through funded issuer-specific chips; reserve stakes and payout exposure, preserve funded overflow claims ([§4.21](#sec-4-21)). |
| Private pet ownership transfer | Pocket Cash only; reserve actual funds and receiving capacity before settlement. |
| Employment, wholesale, payroll, appropriations and owner contributions/distributions | Configured agreement or authorized entity settlement account; never silently use personal funds. |

For each ordinary retail purchase, default to Checking if sufficient, otherwise preselect Pocket Cash if sufficient, and show both methods and the selected source before confirmation. The player may change to any eligible method; a stale selection fails without falling back. One source per purchase; no split tender, automatic transfer, remote ATM or overdraft. Purchases and receipts remain atomic, including taxes. Cash payments cannot exceed the $10,000 carrying limit, but lawful retail above that amount remains possible via Checking. Merchants can settle receipts into a funded stationary till or business account without treating the till as carried cash. Taxes remain determined by purpose, not tender.

**Bank and ATM access ([§4.20.4](#sec-4-20-4)).** Checking and Savings are unopened at character creation. At a staffed bank teller (09:00–17:00), select Open Checking, review the one-time $50 Pocket Cash fee and confirm. Validate unopened status, actual cash, teller access and bank receiving capacity. Atomically transfer $50 from the resident’s cash lots to bank operating funds, mark Checking permanently open with $0 balance, and issue one receipt. This fee is a tax-exempt service charge, not a deposit or opening balance. Duplicate confirmation returns the prior receipt; insufficient funds, unavailable teller or cancellation leaves all state unchanged. Checking remains open at $0. An accessible ATM operates 24 hours and permits cash deposit/withdrawal and Checking-to-opened-Savings deposits only after Checking is opened. The teller alone opens accounts and transfers Savings back to Checking. Other bank services are free; no remote financial transfers via phone or journal. Unopened accounts display Unopened, not spendable balance. A legal fee assessed before opening Checking remains outstanding without automatic cash collection; later explicit settlement follows [§4.6.6](#sec-4-6-6). No account opening charge for residents whose existing valid Checking predates this rule.

**Savings opening.** At a valid teller, select Open Savings, review the $500 opening transfer, and confirm. Validate $500 available in Checking, the unopened state and teller access. Atomically debit Checking by $500, credit Savings by $500, mark the account permanently open and post one receipt. This is a transfer, not a fee, expense, tax or earned-income event. No property, job, faction, age-of-account or lifetime-earnings requirement. Opening fails without state change if funds or access are insufficient; duplicate requests return the original result. Once opened, Savings remains open even at $0.

**Savings access.** Deposit from Checking at an ATM or teller in any positive whole-dollar amount. Withdraw from Savings into Checking only at the staffed teller during opening hours, with immediate settlement on confirmation. No direct cash deposit/withdrawal, direct spending, fee deduction, garnishment for ordinary legal obligations, interest, inactivity fees, lock-in timer or automatic sweep. Deposit cash into Checking first; withdraw cash only from Checking. Account ownership, balances and opening receipt persist independently of devices, housing, rank and death.

**Settlement and capacity rules:**

- Checking and opened Savings have no gameplay maximum. Each uses nonnegative signed 64-bit integer dollars; checked arithmetic rejects technical overflow without truncation, wraparound, transfer or hidden loss. No balance-based eligibility tiers.
- A payout that exceeds physical receiving capacity may credit only the fitting amount where the underlying payout supports partial settlement; preserve the remainder at its actual source as a funded claim or world lot. All indivisible purchases, bank transfers and trade confirmations reject insufficient funds/capacity. ATM withdrawal also checks actual cash reserve. Show the maximum available amount, and never auto-route excess into Checking.
- Bank transfers and retail require a positive integer amount and a single explicit confirmation. Transfers are not income or expenditure; do not count them as new money or assess tax. Revalidate account ownership, access, source, destination and revisions at commit.
- Assess $100 per death recovery and $150 per formal arrest once per event, including both in a linked pursuit-death booking. Post each full fee as a distinct obligation; immediately pay the lesser of unpaid fee and available Checking. Unpaid portions remain outstanding indefinitely until explicitly settled from Checking; no interest, automatic future-wage seizure, automatic Savings withdrawal or negative account balance. A combined event settles death first, then arrest. See [§4.6.6](#sec-4-6-6) and [§4.19.9](#sec-4-19-9).
- Income and wealth milestones are read-only accomplishments, not banking gates. Maintain lifetime settled gross/net earnings, spending and loss statistics without counting deposits, transfers, starting grants or reversals as new income.

Physical currency movements, Checking, Savings and all NPC/business accounts use the same atomic transaction infrastructure. Pocket Cash is never an independently writable balance. Log the origin, destination, amount, reason and associated event ID for every movement. A failed transfer must not partially debit one side, and reloading or repeating an event must not pay it twice.

<a id="sec-4-6-2-1"></a>
##### 4.6.2.1. Physical currency and valuables

Cash is a tangible world item, just like jewelry, drugs, garments and other loot. Every note bundle has a stable item/lot identity, integer monetary value, current holder, legal owner/provenance and canonical location. A visible wad, stack on a table, dropped bundle, register contents, safe contents or cash held by an NPC represents actual assets, never a decorative proxy that awards new money. Cosmetic props must be clearly noninteractive. Cash may be carried, handed over, placed, dropped, stolen, stored, confiscated or deposited through KLASP and the common inventory/transaction services.

**Required representation:** use fungible currency lots measured in integer dollars, with visual bundle variants based on value. No simulation of individual banknotes or denomination/change puzzles is required. Cash occupies a dedicated, non-grid carried pocket container with the existing $10,000 value cap; this preserves the approved starter inventory and avoids forcing a bag purchase to carry money. Cash in accessible carried bags may also count toward that same cap; no bag, hand or nested container bypass. Cash stored at home, in a safe, register, evidence locker or another resident’s inventory does not count toward the player's Pocket Cash. A bundle may be selected, inspected, split, merged, transferred or dropped through the same item interface as other assets. Cash can be placed in ordinary storage grids using the footprint in [§4.14.1](#sec-4-14-1); the dedicated pocket container accepts currency only. Equipped/held cash remains counted once. A resident's spendable cash is the sum of eligible accessible carried lots, not an independent account.

| Operation | Required outcome |
|---|---|
| Pick up visible cash | Direct KLASP Take Cash action; transfer actual value up to remaining capacity, leave remainder at the source with its provenance. No automatic award from walking nearby. |
| Give or receive cash | Focus resident, select Give Cash or Collect Payment when eligible; choose amount and confirm; transfer exact lots on handover commit. |
| Pay cash | Reserve actual payer lots, transfer to seller till/pocket or authorized collection container; confirm final total. |
| Deposit / withdraw | Deposit moves actual lots into bank custody and credits Checking; withdrawal debits Checking and transfers funded currency from ATM/bank reserve. Savings deposits and teller-only withdrawals are bank-ledger transfers and move no physical lots. Insufficient reserve fails explicitly. |
| Loot body / register / safe | Open authorized or physically reachable source through KLASP; inspect and select actual contents. Theft changes possession and preserves provenance; it does not grant clean title or erase evidence. |
| Drop / stash | Move selected value into a world bundle or storage container; reduce Pocket Cash immediately on commit. |
| Death / formal arrest | Apply existing permanent-loss rule to carried currency lots once, including bag contents; record loss/forfeiture sink or evidence custody as applicable. Stored currency survives unless independently seized. |

Bank reserves are backed by the declared monetary supply/settlement model. Deposits and withdrawals change custody and account liabilities together; do not double-count reserve cash and deposit liabilities as new money. Explicit external funding/imports and creation grants are the only permitted supply sources. NPCs, shops, dealers and factions use actual funded currency containers for cash settlement; bank payments remain ledger transfers. Cash receipts and wages may use a direct handover or an authorized physical collection source, but no UI credit without a matching item movement. Overflow remains at the source as a physical lot or funded claim. Preserve lot lineage on split/merge; value is conserved exactly. No per-frame collision or physics simulation is needed for stowed cash.

Jewelry is a real item (wearable or loose), not a generic cash award. It can be taken, worn in compatible slots, stored, handed over or sold at a funded shop/pawn service; resale converts property to money only upon a committed transaction. Drugs retain their six commodity definitions, stacks, cost basis and legal metadata ([§4.8](#sec-4-8)). All three share world pickup, inspection, transfer, storage, ownership and evidence rules; only category-specific capabilities differ.

<a id="sec-4-6-3"></a>
#### 4.6.3. Businesses and employment

Commercial premises can be rented or acquired by eligible players, NPCs and factions; Paradiso includes one simple private commercial title-transfer scenario ([§4.20.1](#sec-4-20-1)) and the additional casino transfer/lease scenario ([§4.21](#sec-4-21)). Broad property markets remain later work. A business has an operator, premises access, inventory, prices, cash/bank funds, employees, wage obligations and supplier relationships. Renting a storefront does not magically supply a viable business or transfer the previous tenant's inventory.

A player with valid business management rights can stock goods, set permitted prices, sell goods, hire and dismiss willing employees, assign work and collect actual profit. Management rights derive from ownership or an explicit agreement, never a Role. Passive owners may delegate management; faction and employment restrictions still apply under [§4.7](#sec-4-7). Hiring creates an agreement defining pay, tasks and supervisor permissions. Employees use their own NPC schedules and needs. Crew payments use the same transaction rules.

**Required Paradiso management scenario:** Provide one functional grocery/general store that can be operated by an NPC or transferred to the player through a testable commercial lease/management agreement. Support one hired worker, a restock order, sales and wages, and one simple transfer of profits. Include at least one eligible Union worker and a nonmember wage comparison, tax receipts, a funded labor-dispute resolution and a public funding transfer. Defer full market competition, complex manufacturing, additional tax types and franchise management.

**Business financial separation.** Each business owns a distinct operating bank account and stationary cash till, with ownership shares totaling 100%, actual inventory, liabilities and commitments. A personal contribution is an explicit Checking-to-business-bank transfer (or a confirmed cash contribution into its till); it changes capital, not sales or wages. A business never draws a player's Checking or Savings automatically. Use its own funds for supplier purchases, leases, maintenance, payroll, taxes collected and approved expenses. A withdrawal by an owner is an authorized distribution, not gross revenue or taxable employment income under the two-tax model. For the Paradiso sole-owner scenario, all ownership shares belong to the current owner; a management-only agreement grants no equity or automatic profit claim.

Before a new funded commitment or distribution, reserve accrued unpaid wages, collected taxes not yet remitted, all scheduled payroll, rent/Bills and confirmed supplier obligations due within the next three world days, and the nonduplicated weekly sinking reserve in [§4.6.4.1](#sec-4-6-4-1). Reserve exact known amounts, not a fabricated balance. If funds are inadequate, block distributions and new discretionary commitments, show the funding shortfall, and preserve existing claims. Calculate distributable cash as max(0, settled operating cash plus bank balance minus the union of outstanding commitments and required reserves, each commitment counted once), further limited to positive accumulated realized profit not already distributed. A capital return is not supported in Paradiso. Distributions settle from funded business bank balances into owner Checking; deposit physical till proceeds through a valid bank interaction first if needed. Report gross sales excluding collected tax, cost of goods sold, operating expenses, accrued wage and maintenance liabilities, realized profit and owner contributions separately. Opening reserves and contributions are not profit. Use committed postings and cost-basis lots, not displayed estimates, as authoritative.

Casino businesses additionally reserve chip redemption, committed wager exposure, prize pools, jackpots and outstanding payout claims before any discretionary commitment or distribution, without double-counting liabilities. Chip purchases are not sales, and stakes are not realized revenue until settlement. See [§4.21.2](#sec-4-21-2).

<a id="sec-4-6-4"></a>
#### 4.6.4. A living-cost economy and customization market

Customization is a major economic goal, not an unlimited menu of free unlocks. Each store has its own assortment, finite stock, supplier costs, sale prices and funds. Physical garments and furniture are item instances; haircut and tattoo services consume a configured supply unit and staff time. Preview is free, confirmation charges once. Purchased clothing is permanently owned unless explicitly sold or lost under an applicable item rule. Changing clothes is free at an accessible wardrobe. Never charge again to equip an owned item or color variant already purchased. A new variant is a separate SKU unless unlocked by the item definition.

**Starting balance sheet:** $100 Pocket Cash, $50 Checking opening fee; both accounts initially unopened. Checking has no balance cap once opened; Savings opens with a $500 transfer at a staffed bank teller. Financial accomplishments never restrict account capacity. Wage amounts below are gross base wages before Union adjustment and withholding; eligible retail prices are pre-tax base prices unless explicitly stated otherwise. Show the actual payable total and payment options before confirmation.

| Income or expense | Paradiso tuning target | Route / source |
|---|---:|---|
| Independent errand | $35–75 | Pocket Cash; requester budget |
| Service shift (25.6 active real minutes) | $140–200 | Checking; store payroll |
| Hospital/police shift (25.6 active real minutes) | $180–240 | Checking; funded payroll |
| Independent/group assignment | $100–400 | Pocket Cash; buyer/treasury |
| Merchant margin | 20–35% gross before costs | Business ledger; not guaranteed profit |
| Basic meal | $8–18 | Pocket Cash or Checking |
| Residential rent | $420 per seven world days | Pocket Cash or Checking; landlord |
| Shop lease | $1,400 per seven world days | Pocket Cash or Checking for personal lease; business ledger for firm lease |
| Basic top / trousers / shoes | $25 each for starter SKUs; $25–65 for other basic variants | Pocket Cash or Checking |
| Premium jacket / outfit pieces | $150–450 each | Pocket Cash or Checking |
| Hairstyle / dye | $25–90 | Pocket Cash or Checking |
| Small / elaborate tattoo | $80–450 | Pocket Cash or Checking |
| Accessory | $15–180 | Pocket Cash or Checking |
| Furniture | $50–350 | Pocket Cash or Checking |
| Luxury clothing set | $1,000–1,500 | Pocket Cash or Checking |
| Entry handgun / long gun | $550 / $700 | Pocket Cash or Checking; licensed stock; full catalog in [§4.17.1.1](#sec-4-17-1-1) |
| Hospital / death recovery fee | $100 | Checking, including safehouse recovery |
| Formal arrest fee | $150 | Checking |
| Owned residential Bills | $140 per seven world days for the initial residential lot; lot-specific component schedule in [§4.6.6](#sec-4-6-6) | Pocket Cash or opened Checking |
| Owned commercial Bills | $420 per seven world days for the initial commercial lot; lot-specific component schedule in [§4.6.6](#sec-4-6-6) | Personal or business funds under recorded payer agreement |

**Initial pacing.** Keep the starter $100 grant and existing gross wage ranges. Three separate $25 starter clothing purchases each incur $1 tax, leaving $22; a single $75 combined transaction incurs $2 tax and leaves $23. Opening Checking costs $50 in addition to clothing; after separate starter clothing purchases, earn at least $28 more cash before opening. A $170 ordinary service shift incurs $10 withholding and pays $160 net before other expenses. At that rate a $2,500 home takes 16 whole shifts before expenses, not a guaranteed acquisition timeline. Track $500 emergency reserve (Savings balance), $1,000 equipment budget (available personal Pocket Cash plus Checking), $2,500 residential title and $5,000 commercial title (actual title acquisition), and $10,000 established capital (personal net worth) as descriptive, non-gating milestones. Latch each accomplishment on its first qualifying committed state and show current values separately. No rewards or new money are created by these milestones. Price changes depend on authored configuration, condition, stock and explicit market events; no automatic inflation, global player-wealth multiplier or hidden price scaling. Loans, consumer credit, mortgages, interest, overdrafts and investment products are outside Paradiso scope. Existing contractual claims and assessed obligations are not new lending mechanics.

<a id="sec-4-6-4-1"></a>
##### 4.6.4.1. Weekly affordability and work pacing

The 96-minute day preserves the prior relationship between a world day, a standard shift and recurring necessities. A standard paid shift requires 25.6 normal-equivalent active minutes (1,536 action-simulation seconds, equal to 6 hours 24 minutes of world time). Gross pay per shift is unchanged; work must actually complete. The baseline service shift is $170 gross, $10 withholding and $160 net; an eligible Union shift is $179 gross, $11 withholding and $168 net. This is one normally scheduled shift per world day; additional shifts require actual employer demand, funds, availability and fatigue checks. Reopening a job does not reset its daily limit. Emergency public-service segments remain separately budgeted. Do not multiply real-time earnings by 3.2 simply because the day is longer.

Residential rent is $420 and a shop lease $1,400 per seven world days. Standard residential/commercial owned-lot Bills are $140/$420 weekly. These preserve the former daily cost rates, with integer rounding for other lot classes; itemization totals are authoritative. Rent includes tenant utilities, and an owner pays Bills, so a resident is not charged both residential rent and ownership Bills for the same occupied tenancy. One-day notices and grace periods remain world-time intervals. Weekly is seven elapsed world days from the agreement/acquisition anchor, not a forced Sunday charge. A normal unslept week is 672 active real minutes at scale 1; pause and dilation can extend wall-clock duration and validated sleep can shorten it.

Affordability benchmark: seven $170 non-Union service shifts settle $1,120 net. A standard rental costs $420; three $12 Taco Meals plus three $14 Burger Meals per day cost $546 per week (3% tax rounds to $0 per separately bought meal at these prices), leaving $154 for optional goods, recovery and savings. This benchmark represents a demanding no-sleep day with 150 hunger growth and six 25-point meals, not forced eating or guaranteed employment. Sleeping, cheaper food, better work and ownership change the result through their actual rules. The $100 arrival cash, account-opening fee, title prices, retail catalog, taxes and legal fees remain unchanged. Wealth growth is possible but housing and food remain material commitments.

Economic work duration is stated separately from action timing: scale the baseline cash service task to 9.6 minutes; leave trading/custody minigames, combat, handovers, social exchanges and sentence seconds at their existing action-time durations. Other assignments require their authored travel/work and budget; no new daily stipend. Need accrual uses equivalent simulation time during dilation and event-aware sleep; sleep recovery remains 25 rest/fatigue points per world hour. Weather does not introduce additional hunger or exposure meters.

Businesses additionally retain a weekly sinking reserve: for each next rent/Bills charge reserve floor(next amount × elapsed billing-period seconds / full billing-period seconds), with exact integer-rational arithmetic. Once that charge enters the three-world-day horizon, reserve the full amount instead. Count the obligation once using the greater of its sinking reserve or due-horizon amount, alongside distinct payroll/supplier liabilities. Initial prepaid rent starts the next sinking period at signing; assessed unpaid invoices remain fully reserved separately from the next period. These are restrictions on distributions, not debits or income. Private and public cash is never created to meet them.

<a id="sec-4-6-4-2"></a>
##### 4.6.4.2. Population-scaled food and civilian livelihoods

Ordinary retail/display defaults remain small, but staple-food wholesale capacity is an explicit exception needed for 500 people. Plan up to six full-meal-equivalent portions per admitted person per world day (3,000 at full population), not six inventory units regardless of nutrition. One equivalent is 25 hunger points; smaller foods contribute their actual fraction. The initial civilian supplier/retailer ledger funds a three-day safety stock of 9,000 equivalents distributed across supplier storage, venue storage and existing household/institutional stocks; count a portion once by item/lot ID. It is initial scenario stock, not a recurring free grant. Initial mix for the fully funded benchmark is 25% Big Bowl, 25% Vegan Big Bowl, 25% Taco Meal and 25% Burger Meal equivalents; individual shops may specialize. Supplier acquisition cost is 70% of configured base retail price rounded once per ordered SKU subtotal, preserving a viable gross margin before wages and premises costs. Player retail prices do not change simply because population grows.

Food wholesale orders may batch up to 500 portions per order with one-world-day lead time, subject to actual funded supplier capacity. Other retail supplier orders retain their ten-unit default. Daily stock review at 00:00 requests only the funded quantity needed to restore the three-day target after existing inventory and in-transit commitments; do not create goods until the declared import delivery commits. Venue replenishment reserves real lots and carrier tasks. Keep bulk storage container capacity/anchors sufficient for the committed inventory; a nominal stock number is not an infinite retail shelf. Local processing and sales consume the same goods once. Paid imports debit actual business/institution accounts and credit the declared outside source. If funding or delivery fails, expose shortage and seek valid substitutes; never synthesize meals inside an NPC.

Provide enough real store/service roles, private employer budgets and declared off-island civilian service-contract revenue to support the authored working population. The scenario manifest lists every resident's employer or alternate funded livelihood, housing/accommodation and initial assets; unemployment is allowed, unsupported negative balances are not. Each employer's scheduled external income is tied to actual completed contract output and a declared external payer, not a shortage-triggered subsidy. Public services use their distinct appropriations. Initial grants and supplier capital appear once in the scenario ledger; workers earn subsequent money through actual tasks. Population growth increases planned demand/capacity prospectively, never reprices already accepted purchases or doubles historical stock. Validate the seven-day 500-person economy against [§7.2.7](#sec-7-2-7) before declaring the content complete.

<a id="sec-4-6-5"></a>
#### 4.6.5. Taxation, government finance and public payroll

**Canonical rates:** Income tax is **6%** of eligible gross legitimate employment earnings. Sales tax is **3%** of the taxable pre-tax retail consideration. These rates and the Union's 5% wage adjustment are approved rules, not game tuning targets. Apply the same rules to the player and NPCs. No annual return, manual filing minigame or additional tax application is required. Tax collection is an authoritative transaction posting, never an independent balance deduction by the HUD.

| Transaction | Tax treatment |
|---|---|
| Legitimate funded job, shift or paid employment duty, including police, Government, Military, medical and Union representative payroll | Withhold 6% of gross earnings, including the Union wage adjustment where eligible. |
| Lawful retail goods and paid retail services, including meals, clothing, phones, weapons, appearance services and pawn retail sales | Add 3% to the taxable pre-tax sale price. |
| Rent, lease, title transfer, scheduled property Bills, bank Checking opening fee, marriage registration, pawn acquisition from a resident, public medical/recovery/arrest fees, fines, tips, gambling stakes/payouts/chip exchanges/gaming fees, pet ownership transfer fees, gifts, transfers, bank deposits/withdrawals, supplier wholesale purchases and owner profit distributions | No additional tax under the initial two-tax model. Legitimate employment pay remains taxable regardless of its funding source. |
| Illicit trades, theft, loot and criminal assignments | No automatic tax assessment or disclosure; known legal offenses and obligations remain under [§4.19](#sec-4-19). A legitimate wage or retail transaction does not become exempt because of the actor's affiliation. |

Classify transactions by their actual configured economic purpose; payment route, faction and recipient do not determine taxability. An authorized legal job paid in cash is still subject to withholding. Tax neither legitimizes proceeds nor reveals unknown criminal conduct. No double assessment on moving money between accounts, collecting a previously settled claim, or spending previously taxed wages except the separate retail sales tax. No additional business profit, property or transfer tax is required in Paradiso.

**Wage settlement:** Determine base wage under the agreement and snapshot eligible Union membership at completion of the earned work segment ([§4.7.5](#sec-4-7-5)). Round the 5% adjustment to the nearest whole dollar, halves up (R); add to base to obtain gross. Aggregate base work earnings within each earned agreement/membership-status segment before rounding; incremental accrual within that segment posts the difference of cumulative rounded bonuses, not separately rounded ticks. Withhold 6% of gross using the same rounding. Employer cost equals gross; employee receives net; government receives withholding. A $180 eligible Union shift yields $189 gross, $11 tax and $178 net. The same nonmember shift yields $180 gross, $11 tax and $169 net. Compute Union bonus = R(base × 5/100), gross = base + bonus, withholding = R(gross × 6/100), net = gross − withholding. Tax applies only to funded gross actually settled. For a partial wage settlement, find the largest gross amount permitted by employer funds and the receiving capacity of both net payment and tax posting; retain the unfulfilled gross at the actual source as a claim. Do not tax an unfunded claim or reduce the wage by an additional employee contribution. Record the unpaid gross and its frozen eligibility/rate snapshot where funds or receiving capacity prevent settlement. For partial payment compute cumulative tax on cumulative gross settled minus tax already posted, so rounding, capacity, later membership changes and repeated collection cannot alter the original obligation. Reserve all postings together; no negative balances or extra money. Only settled gross eligible earnings count once for earned-income milestones; net receipts remain the actual credited funds.

**Retail settlement:** A $960 taxable purchase incurs $29 tax and totals $989; a $980 purchase incurs $29 tax and totals $1,009; a $971 purchase totals $1,000. Each lawful retail transaction accepts either Pocket Cash or Checking if the selected source can fund the whole total. Sales tax = R(taxable subtotal × 3/100). Round discounts once per transaction before computing the taxable subtotal; use the same R rule. A $1 taxable purchase has $0 sales tax; no minimum tax. Calculate tax once on the taxable subtotal after valid discounts; route payments by transaction purpose ([§4.6.2](#sec-4-6-2)). Reserve buyer funds and item stock before commitment. Seller receives the pre-tax sale consideration, government receives tax; a failed transaction moves neither goods nor tax. Receipts identify subtotal, tax, total and selected method. A supported reversal references the original committed posting and reverses its tax once; no refund may exceed the original funded amount. Refunds use the original method, subject to receiving capacity; preserve a funded refund claim if cash capacity prevents receipt, without rerouting it automatically.

For cash settlement, split and move actual currency lots into an authorized public collection container or bank custody with backed treasury credit; do not credit government Checking while leaving the same tax value in the merchant's till. Collection containers and settlement liabilities are reconciled without double counting. Public payroll and inter-account appropriations use the existing atomic money/lot infrastructure. Collection of taxes does not change total monetary supply. Every external appropriation records its source, amount, destination and reason as an explicit funding event.

**Government and department accounts:** Government administration holds the public treasury. The police department, Military, Government administration, hospital/medical response, custody and other approved civic services receive purpose-scoped appropriations into distinct operating accounts. Local tax receipts contribute to these budgets; the President administers the public treasury through authorized budget decisions, not personal ownership; the Chief of Police and General control only authorized departmental expenditures. Initial allocation default for locally collected tax revenue: 70% to police operations and 30% to civic services, distributed at 00:00 each world day through recorded budget allocations. Round the police allocation to the nearest whole dollar, halves up; assign the remainder to civic services. Carry unapportioned receipts forward with their original IDs until allocation commits. This ratio, starting reserve and external appropriation schedule require measured balancing. Fines and public legal fees go to the applicable government collection account, not to officers or a police arrest-revenue budget; damage liabilities retain their lawful recipient. Do not reward arrest volume with direct commission or departmental revenue.

**Essential-service funding:** With the 500-person island model, with the resident allocation in [§4.11](#sec-4-11), local tax receipts alone cannot be assumed to fund even payroll. Use scheduled declared outside government appropriations and a protected reserve sufficient for essential payroll, custody, emergency medical response and the specified 0–6-star response. At world initialization, fund a protected reserve equal to three times the maximum daily essential commitment total (gross payroll for all scheduled essential staff including all commissioned city police and sheriff posts, seven Government officials and all 50 authorized Military positions, essential supplies, custody, medical and response operating costs, and the scheduled Sunday personnel/equipment arrival commitment). Fund day-one essential operating commitments separately from this reserve. At 00:00 each day, a declared off-island appropriation equal to the next day’s maximum essential commitments is posted once using a fixed budget schedule calculated at world initialization. The treasury allocates essential costs to their respective operating accounts before discretionary spending. Each amount is a whole-dollar sum of funded schedule line items. Recompute the appropriation schedule only at a versioned budget change or scheduled weekly budget review (every seven world days), effective next day; never trigger an unscheduled appropriation from a low balance. The three-day reserve is excluded from discretionary funds. Do not invent funds upon a shortage or weaken valid response floors. If the protected reserve would be breached, defer discretionary commitments and record the funding need; the scenario must pass the funding stress gate in [§6.4.3.1](#sec-6-4-3-1). Off-island funding is a disclosed part of the island's open economy, not a second hidden economy. Public-service wages recirculate through ordinary spending and taxation; taxes on police pay are not new outside revenue.

Police, Government, Military and civic department budgets cover payroll, authorized supplies/equipment, training, repair, maintenance and assignments. Appropriations name purpose and spending authority; outstanding commitments reduce available funds. The Chief, General and authorized Government officials may manage their respective authorized departmental expenditures but may not authorize unrestricted transfers to personal accounts. Existing second-approval, conflict and misconduct rules apply. Additional funds allow discretionary patrols, training, equipment maintenance and overtime; constrained budgets defer nonessential purchases/assignments and can produce observable staffing pressure. Never change legal grounds, guilt, mandatory response profiles or essential service availability to represent discretionary funding. Officers remain ordinary persistent residents outside their duty assignments, with actual wages, possessions, needs and relationships.

**Presentation:** Show net earnings in contextual feedback; the Town application's Finances tab records base pay, Union adjustment, gross, withholding, net and payment/claim status alongside [§4.6.6](#sec-4-6-6) reporting. Retail confirmation shows subtotal, tax and final total. Permission-filtered Duty/Organization views expose actual department allocations, available/reserved/committed amounts and roster; appropriate officials may inspect public receipts and appropriations. Public notices and conversations communicate known service conditions; no omniscient account access or additional phone application. Use observable changes in staffing, supplies, repairs and character dialogue before abstract management indicators.

<a id="sec-4-6-6"></a>
#### 4.6.6. Financial obligations, property costs, appraisal and reporting

**Obligations.** One canonical obligation record stores ID, debtor, creditor, kind, assessed amount, settled amount, outstanding amount, creation source, due time, grace deadline if applicable, state and settlement receipt IDs. Recovery and arrest fees are assessed and partially settled at their originating event; later repayment is a player-confirmed Checking transaction at a staffed bank teller or authorized public payment counter. Finances/Legal display each obligation and outstanding total. Choose obligation IDs and a positive amount not exceeding available Checking or outstanding balance; allocate explicitly, or oldest assessed first with stable-ID tie-break if multiple selected. The recipient is the applicable government collection account, not the arresting officer. Fees are not fines, Bounty or new grounds for arrest; nonpayment alone does not add stars, custody time or interest. No automatic future debit. A payment or replay never assesses a fee again. Keep outstanding legal fines and damage liabilities separately categorized and use their existing lawful recipients and consequences. No payment draws Savings or changes guilt.

**Rent and Bills.** Initial rent is due at lease signing, then every seven world days at the original signing time. Notify the payer one world day before each due time and at delinquency. At due time create the obligation once; payment at the property manager is explicit and uses the permitted route. One world day grace follows missed rent; terminate the lease and move possessions to reclaim storage if unpaid at expiry, retaining the unpaid claim without new rent charges after termination. No late fee. Title owners owe no rent to themselves. Lease rent includes normal utility/service costs; the owner pays the lot's Bills unless an explicit commercial agreement assigns the business as payer. No double assessment to tenant and owner.

Each owned private property, including an active or inactive safehouse and commercial property, has a lot-specific recurring Bills record. The first invoice is due seven world days after acquisition, then every seven days at the original acquisition time. Each bill combines the configured components into a single total per lot and billing period, presented as **Bills** in Finances and property management. All amounts are whole dollars, fixed per lot class, tax-exempt. An authored lot chooses exactly one class; use the following defaults unless the lot has a versioned explicit itemized schedule. A safehouse designation changes neither class nor payer.

| Lot class | Electricity | Water | Waste | Routine upkeep | Property service charge | Total / 7 days |
|---|---:|---:|---:|---:|---:|---:|
| Small room/compact owned dwelling | $19 | $12 | $7 | $35 | $9 | $82 |
| Standard residence (initial $2,500 lot) | $28 | $19 | $12 | $70 | $11 | $140 |
| Large residence | $58 | $35 | $23 | $140 | $36 | $292 |
| Standard commercial (initial $5,000 lot) | $82 | $47 | $23 | $233 | $35 | $420 |
| Large commercial | $163 | $82 | $47 | $373 | $82 | $747 |

Each component names a funded receiving service account (utility provider for electricity/water, municipal collection for waste/service charge, recorded property service provider for upkeep). Create one parent invoice with stable lot/period ID, owner/payer snapshot, component amounts and payee IDs; child lines are not additional liabilities. Player selects Pay Bills at property manager; choose one lot's full unpaid invoice total or all outstanding invoices for that lot, choose Pocket Cash or opened Checking (entity funds for business payer), review itemization and total, confirm. No split tender, partial settlement or automatic debit. Atomically debit payer, distribute component amounts, mark paid and issue receipt. Duplicate requests return original result; stale balance or unavailable payee fails without partial payment. NPC owners follow same funded settlement. Reserve future business Bills under [§4.6.3](#sec-4-6-3). Notify one day before due, at due and when one-day grace expires. Unpaid invoices remain outstanding; after grace flag overdue and defer nonessential cosmetic upkeep, no automatic eviction, title loss, shutoff, or late fee. A new invoice accrues each period regardless of arrears. Safehouse change, death, arrest, sale and lease changes cannot erase assessed invoices. On title transfer preserve old debtor's invoices and cease future assessment to old owner; start new schedule prospectively. Finances lists due/overdue total per lot and across properties, next due date, component breakdown, receipt and payer. No remote payment. Property title and Bills are separate from authorized one-off repairs and rent. Bills include routine upkeep; never assess a second legacy maintenance charge for the same period.

**Resale and appraisal.** Pawn stock is finite. For each supported used SKU set a reference base retail price, condition integer 0–100 and appraisal eligibility. Initial shop offer = R(reference price × condition/100 × 60/100); shop resale base = R(reference price × condition/100 × 85/100). Minimum payable quote $1 for eligible items with positive condition; condition zero or unsupported/prohibited items receive no offer. Where an existing item lacks wear simulation, condition is 100; never invent wear solely to reduce price. Shop purchase from a resident is acquisition of used stock, not employment or taxable retail; onward lawful retail sale adds 3% tax. Validate actual owner/provenance, shop budget, inventory room and payout method. No guaranteed buyback, automated conversion of stolen items to clean title, or sale from inaccessible storage. Quote snapshots remain fixed until cancellation, invalidation or one world-hour expiry; do not reroll on reopen. Refunds are separate reversals, not appraisals.

**Finances read model.** Show Pocket Cash, Checking, Savings status/balance, stored owned cash, pending claims, due obligations, net worth, recent receipts, next bills and category statistics. Net worth = resident-owned physical cash (carried plus stored, counted once) + Checking + Savings + authorized personal property reference values + personal owned eligible item appraisal values + ownership-share value of businesses + valid collectible receivables − outstanding personal liabilities. For owned businesses, equity = entity cash/bank funds + inventory and owned assets valued at their recorded reference/appraisal value + collectible receivables − entity liabilities; apply ownership share using R, preserving signed value. Exclude leased property, issued equipment, stolen assets without legal title, restricted evidence, third-party funds and faction/government assets. Exclude assets from personal totals if already included in business equity; include a given title/item/receivable/obligation once by canonical ID. Use the fixed authored title prices for property, the pawn rule for supported items, and $0 for unpriced personal items with an explicit unvalued label. For business inventory use remaining acquisition cost; do not count its original purchase expenditure again. Report net worth as an estimate, not available money or guaranteed sale proceeds. It may be negative; calculate signed totals with checked wide arithmetic. Do not expose other residents' private finances without permission.

Statistics are derived from committed ledger events: lifetime settled gross wages, Union adjustments, net wages, other earned receipts, retail/operating expenditure, income and sales taxes, fines, recovery/arrest fees assessed/paid/outstanding, permanent cash/item losses, business distributions and realized trade profit. Record assessment separately from payment; realized profit is sale proceeds less allocated cost basis and authorized selling expenses. Transfers, deposits, owner contributions and grants are separately labeled and excluded from earned income. Use event and reversal IDs; a reversal adjusts the original category without inflating lifetime activity. Separate lawful and illicit income categories in the resident's private view; this view is not a public law-enforcement evidence source.

**Savings goals.** Once Savings is open, allow up to ten named goals with a positive integer target, unique stable ID, creation time and user-selected priority. Create, rename, edit, reorder and delete through Finances; these metadata operations move no money. Display progress as min(Savings balance, target) / target for each goal, explicitly labeled shared balance (goals are not separate accounts, reservations or additive balances). A completion notification posts once when the balance first reaches each target revision. Goals never change withdrawal permissions or automatically transfer funds. Finance metadata can be edited without a phone through the existing journal; all monetary actions still require their physical interaction context. Notifications include committed payment receipts, upcoming rent/Bills, missed bills, wage claims, blocked transactions and fee balances; persist unread state and deduplicate by event ID.

<a id="sec-4-6-7"></a>
#### 4.6.7. Banking and Finance Engineering Integration

Economy validates economic purpose against the versioned PaymentPolicy, not an arbitrary UI-selected class. Resolve access, open-account status, tender, available balance, physical cash capacity, recipient capacity, quote, tax, obligations and revisions before committing. All monetary commands use stable request IDs. Persist the account opening receipt, fee assessment and immediate settlement, reserve changes, transfers and property-cost schedule updates with their originating transaction or recovery event. Publish scoped SavingsOpened, BankTransferCommitted, PaymentSettled, ObligationAssessed, ObligationSettled, BillDue, BusinessReserveChanged, DistributionCommitted and AppraisalCommitted events. Consumers derive projections and notifications from committed events only; event replay must not alter balances or duplicate obligations. Financial goal edits use their own metadata revision and never call the money settlement API. Validate all new commands in loaded and abstract simulation using the same policy. Log rejected context, unavailable funds, stale revisions and checked overflow without revealing private finances to unauthorized actors.

<a id="sec-4-7"></a>
### 4.7. Factions, Careers and Progression

**Subspecifications:** [Residents have memberships and agreements, not Roles](#sec-4-7-1) · [Existing organizations and five tiers](#sec-4-7-2) · [Compatible membership](#sec-4-7-3) · [Entry, exit and promotion](#sec-4-7-4) · [Employment and business restrictions](#sec-4-7-5) · [Orders, crews and ownership](#sec-4-7-6) · [Reputation and personal knowledge](#sec-4-7-7) · [Progression scenario and concrete gates](#sec-4-7-8) · [Government faction, executive authority and election](#sec-4-7-9) · [Military service, roster, recruitment and weekly replacement](#sec-4-7-10) · [Personal crews, companions and loyalty](#sec-4-7-11) · [Italian Mafia Founding Scenario](#sec-4-7-12) · [Government and Military Engineering Integration](#sec-4-7-13)

<a id="sec-4-7-1"></a>
#### 4.7.1. Residents have memberships and agreements, not Roles

Every resident has a stable identity, zero or more faction memberships, zero or more employment agreements, property interests and personal relationships. These are independent records. Being employed does not automatically enroll a resident in a faction. Committing a crime does not enroll anyone in the Italian Mafia or any other organization. Owning a business does not require an occupational class. Citizens is the descriptive population category for unaffiliated residents, including workers, owners, executives and people without housing; it has no membership record, rank ladder or faction-command authority.

The player may independently approach an existing faction or the Military or receive an invitation based on visible accomplishments, referrals, relationship and eligibility. Both routes use the same validation and explicit acceptance. An unsolicited offer is not enrollment.

<a id="sec-4-7-2"></a>
#### 4.7.2. Existing organizations and five tiers

Paradiso contains exactly four joinable formal factions: Law Enforcement, the Union, the Italian Mafia and the Government. The Military is a separately joinable Government service, with its own service-membership record, rank ladder, approval, employment agreement and command chain. It is not an additional formal faction and does not grant Government faction membership. The hospital and other public services remain separate employers/world services. Unaffiliated residents may work, own property, operate businesses or pursue independent crime without joining a faction. Additional gangs, families, agencies, player-founded factions and custom hierarchies are later expansions, not additional formal factions or military branches in Paradiso.

The five approved career ladders have exactly five tiers and must be traversable through normal gameplay in the completed initial game.

| Organization | Tier 1 | Tier 2 | Tier 3 | Tier 4 | Tier 5 |
|---|---|---|---|---|---|
| Law Enforcement | Cadet | Officer | Sergeant | Lieutenant | Chief of Police |
| Union | Union Member | Shop Steward | Business Agent | Vice President | Union President |
| Italian Mafia | Associate | Soldier | Capo | Underboss | Boss |
| Government | Agent | Senior Agent | Director | Vice President | President |
| Military (service) | Private | Corporal | Sergeant | Captain | General |

| Tier | Common progression meaning | Example operational authority |
|---|---|---|
| 1 | Accepted entrant | Receive assignments and use explicitly issued resources; no independent command. Union members retain ordinary employment. |
| 2 | Trusted operative | Perform qualified duties independently; request supplies within budget; Shop Stewards represent consenting assigned workers without command powers. |
| 3 | Local supervisor | Assign a small eligible crew and approve routine work within allocated scope/budget; Business Agents coordinate representatives and negotiate agreements. |
| 4 | Organization deputy | Coordinate eligible crews/representatives, recommend promotions and allocate approved operating budgets. |
| 5 | Organization leader | Set supported priorities, authorize recruitment/promotions, manage organization-controlled assets and approve authorized distributions. |

Law Enforcement cadets cannot independently arrest, search, issue fines or authorize force merely because they are members. Qualified, on-duty officers gain individually configured powers. Union authority is representation and collective employment activity, not control of every worker or business. Italian Mafia rank grants organizational authority, never legal authority. Tier 5 does not allow access to arbitrary private accounts, compulsory obedience or free purchases.

Law Enforcement handles calls, investigations, lawful apprehension and public safety; its station is funded through actual public appropriations. The Union represents civilian workers, resolves wage and workplace disputes and coordinates voluntary collective action; all active members receive exactly 5% additional eligible gross job pay ([§4.7.5](#sec-4-7-5)). The Italian Mafia is an organized family with personal loyalty, legitimate commercial interests and illicit assignments; independent offenders and dealers do not automatically belong to it. Legitimate family-operated businesses use the same ownership, employment, tax and trade rules as any other business. Membership or ownership alone is not proof of an offense. All four factions and the Military use the same simulation, economy, inventory and authority infrastructure.

Provide a recognizable headquarters and persistent authored leadership contacts for each career: police station, Union hall, Mafia social club, Government Headquarters and Military Base. Members maintain individual routines and relationships there and elsewhere, including outside missions. Rank, familiarity and known conduct affect dialogue, access and responsibilities; no faction-wide personality override or artificial combat/stat multiplier.

<a id="sec-4-7-3"></a>
#### 4.7.3. Compatible membership

Multiple compatible memberships are allowed. Compatibility is symmetric, data-driven and checked against every active or suspended membership at acceptance. Military service membership is checked by the same compatibility validator as formal faction membership. A suspended membership still exists; suspension is not a loophole for joining an enemy. An employment contract is checked separately.

**Approved compatibility matrix for Paradiso:**

| Pair | Formal simultaneous membership |
|---|---|
| Law Enforcement + Union | Prohibited for concurrent active or suspended faction memberships; ordinary lawful employment remains a separate agreement. |
| Law Enforcement + Italian Mafia | Prohibited. |
| Government + Law Enforcement | Prohibited. |
| Government + Military | Prohibited. |
| Government + Union | Prohibited. |
| Government + Italian Mafia | Prohibited. |
| Military + Law Enforcement | Prohibited. |
| Military + Union | Prohibited. |
| Military + Italian Mafia | Prohibited. |
| Union + Italian Mafia | Permitted subject to acceptance by both organizations; concurrent executive authority (tier 4 or 5 in both) is prohibited. Conflicted representation, procurement or treasury actions require recusal/delegation. |

A shared member receives separate reputation, rank, obligations and issued equipment in each organization. Higher rank in one grants no authority in another. Taking a job names its sponsoring organization and payment account. Orders involving multiple memberships never combine permissions or silently mix funds. A corrupt officer can commit crimes and make illicit deals without formal criminal membership; misconduct and discovery remain consequential.

If relations change and existing memberships become incompatible, create a conflict record, suspend conflicting command permissions and present an in-world choice through contacts. Do not silently select allegiance or delete progress. Existing safe tasks may finish only if their permission snapshot remains valid; prohibited tasks cancel without inventing rewards. Resignation resolves the conflict through normal departure rules.

<a id="sec-4-7-4"></a>
#### 4.7.4. Entry, exit and promotion

Opportunity lifecycle: **discovered → eligible → offered → accepted → active**, with explicit declined, expired or withdrawn outcomes. Membership lifecycle: **active ↔ suspended → resigned/dismissed**. Promotion is an atomic change within a membership, not a replacement identity.

An offer names organization, initial tier, requirements, expected duties, compensation, restrictions and incompatible commitments. Validate eligibility again at acceptance: reputation, sponsor, qualification, compatible memberships, outstanding sanctions and required available position. A failed check leaves the resident unchanged and explains why. Grant only the permissions of the resulting record. Returning issued assets and revoking access are part of departure; private property remains private.

**Combined promotion design:** Each player step requires an authored milestone mission, measurable performance and trust, and authorization for an available position. Completing the story beat alone does not grant rank. Player performance without the milestone also does not grant rank. NPCs may satisfy the milestone through equivalent recorded rank-specific achievements under [§4.12.4](#sec-4-12-4); they still require the same duty totals, approval thresholds, qualifications, sanction clearance and authorized vacancy. Promotion criteria and progress must be visible to the player; hidden conditions may protect story revelations but must not create an unexplained dead end.

Initial first-promotion requirement: three successful duties, the tier milestone, sufficient faction reputation and supervisor approval. Later promotions use distinct milestones, increased responsibility and configured vacancies. Leadership requires a valid succession event or a designed takeover scenario that removes/replaces the incumbent through recorded outcomes. Takeover is a mission/system outcome, never a UI button that grants rank or deletes a leader. Law Enforcement leadership uses authorized appointment or succession rather than criminal force. Union leadership uses a curated authorized appointment/election or handover with recorded support and succession; no violent takeover or general political simulator. Italian Mafia leadership supports the player authored handover/contest and eligible systemic NPC succession under [§4.9.3](#sec-4-9-3).

Player Government leadership requires the authored election in [§4.7.9](#sec-4-7-9); NPC Government leadership uses the equivalent election under [§4.9.3](#sec-4-9-3). Military leadership requires an authorized appointment after the player authored or NPC equivalent leadership milestone. All five tiers of every career must be reachable in Paradiso. If a superior is unavailable, a configured successor or alternate authorized contact can evaluate the same conditions. Tier 4 can open a leadership opportunity rather than wait indefinitely for a random death. Debug scenarios may seed prerequisites for tests; they cannot substitute for implementable progression.

<a id="sec-4-7-5"></a>
#### 4.7.5. Employment and business restrictions

Jobs include service work, medical response, legitimate management, independent errands and illicit contracts. Job agreements define employer, pay route, scheduled hours, tasks, qualifications, supervisor permissions and termination conditions. Medical qualifications govern treatment authority; an occupation label does not. Owning or managing a shop requires premises access, actual assets and management rights.

Specific positions may restrict outside work or businesses. **Initial configuration:** on-duty police, Government officials and Military personnel cannot simultaneously perform another paid shift; active members of those public careers cannot operate a contraband business; public-service personnel cannot investigate or approve procurement involving their own business; faction treasury officers cannot approve payments to themselves without a second authorized approval. Ordinary lawful employment and passive lawful ownership remain available unless an explicit contract says otherwise.

Show restrictions before accepting employment, promotion or management rights. Conflicts create a choice to decline, resign, delegate or resolve the restriction. Physically possible misconduct can still occur and generate consequences; official interfaces must not grant forbidden powers. All employers use the same funded wage and task framework.

**Union wage agreement:** Every active Union member earns exactly 5% more gross pay for eligible legitimate employment work, including eligible funded service and independent civilian job agreements. The employer funds the increase as part of the wage obligation, not the Union or an external reward generator. Apply once per earned work segment regardless of tier; no stacking by rank, overlapping jobs or additional membership. Suspended, resigned or dismissed memberships do not confer the benefit on future work. Split a shift at a membership-status or agreement change, retaining the eligibility snapshot for each earned segment. All otherwise eligible legitimate work agreements must support the adjustment; employers cannot opt out of the benefit or reduce the agreed base rate on enrollment. Show the cost to the employer before hiring/enrollment and reserve funded payroll where possible; accrued but unfunded wages remain valid claims. Ordinary legitimate employment does not require Union membership. Gifts, tips, loot, profits, illicit trades, nonemployment mission rewards and transfers are ineligible. Separately agreed and funded representative duties may pay ordinary wages subject to the same eligibility and income tax rules; no payment for rank alone. No mandatory membership dues in Paradiso.

The Union treasury receives explicit starting reserves and negotiated employer contributions through funded agreements. Use it for authorized representative compensation, hall operating costs and approved worker assistance. Contributions are voluntary contract obligations separate from the employer's 5% wage adjustment; they cannot be silently deducted from member pay. Assistance is a recorded treasury transfer, not employment earnings. No unauthorized access to employer accounts or tax revenue.

Representation requires a willing worker, a valid affected employment agreement and known claim/issue. Stewards can review authorized wage claims and communicate concerns. Business Agents negotiate funded terms and coordinate up to two eligible representatives; Vice Presidents coordinate up to four; the Union President sets supported priorities, authorizes collective actions and manages the treasury within scope (up to six direct orders). An agreement changes only the explicitly accepted terms and is prospective except for a separately agreed settlement of existing claims. A work stoppage records the voluntary participants and affected scheduled work; nonparticipants continue normally. No compulsory participation, automatic store closure, property seizure or legal enforcement authority. Revalidate consent, access, contract restrictions and funding; normal service availability derives from actual staff coverage. Police involvement requires independent lawful grounds, not a wage dispute or faction identity.

<a id="sec-4-7-6"></a>
#### 4.7.6. Orders, crews and ownership

Orders name issuer, issuing membership, recipient, task, target, allocated resources, deadline and cancellation rule. Validate rank, scope, subordinate relationship, duty availability, skill, access, safety and loyalty. NPCs will be able to decline and explain known reasons. Evaluate willingness through the Personality System ([§4.10](#sec-4-10)), known relationship/loyalty, motivations and feasible alternatives; an order is not an unconditional behavior override. Acceptance reserves the relevant task/resources; completion records actual movement, work and payment. Orders do not teleport people, items or money.

Required command families: follow, guard/patrol an authorized area, deliver items, staff a workstation, perform an authorized restock/trade task, and handle a supported faction assignment. Police also assign cases; Union leadership assigns eligible representation, agreement and collective-action coordination tasks; Mafia leadership assigns territorial or business priorities. A player must be able to inspect active tasks, cancel eligible tasks and see outcomes.

Initial simultaneous direct-order caps by tier: 0 / 0 / 2 / 4 / 6. This is an interface and simulation budget, not the faction's total population. Orders must support actual NPC autonomy and resource constraints. Leaders manage only assets owned by or contractually delegated to that organization. Recruiting requires a willing eligible resident and approved payroll/resources; promotion cannot mint a recruit, weapon or wage.

<a id="sec-4-7-7"></a>
#### 4.7.7. Reputation and personal knowledge

Maintain one independent approval value per resident–faction or resident–Military-service pair, separate from directional personal relationships, Social Profile and legal notoriety. Initial approval range: −100 to +100; thresholds are data-driven. Known favors, completed duties, witnessed harm, communicated betrayal and fulfilled obligations alter approval through reason-coded events. Private wrongdoing cannot alter faction knowledge without a credible observation or report.

Members react using their own knowledge and the information legitimately shared by their faction. Personal relationships can affect willingness or dialogue but cannot override incompatible membership or legal requirements. Leaving preserves history and reputation; rejoining requires fresh eligibility and does not restore rank automatically. No separate faction infamy track or general internal political-voting simulator is required; the authored Union presidency sequence may resolve recorded member support through a curated election or appointment.

<a id="sec-4-7-8"></a>
#### 4.7.8. Progression scenario and concrete gates

Use the following **initial progression requirements** consistently across the five career ladders. Successful duties count only committed outcomes for that organization, once per duty ID; mission retries and unpaid reward claims cannot duplicate duty count. Failed duties can affect reputation but do not subtract historical successes. Promotion checks current reputation, active sanctions and authority again at commit.

| Destination tier | Completed duties, cumulative | Minimum faction approval | Additional requirements |
|---|---:|---:|---|
| 1 | 0 | 0 | Entry task, sponsor/qualification as applicable, compatibility and accepted offer. |
| 2 | 3 | 10 | First promotion mission, qualification and authorized operational vacancy. |
| 3 | 6 | 25 | Second promotion mission, demonstrated supervision and supervisor vacancy. |
| 4 | 10 | 45 | Third promotion mission, completed crew assignment and deputy vacancy. |
| 5 | 15 | 65 | Leadership mission, authorized succession/takeover outcome and leadership vacancy created by that outcome; Government additionally requires the authored election, Military an authorized appointment. |

Initial repeatable-duty reward: $100–$250 for Italian Mafia assignments from its treasury into Pocket Cash, calibrated to task duration/risk. Union duties use explicitly funded representative employment agreements or nonmonetary duty outcomes; eligible employment wages receive the 5% adjustment and 6% withholding. Police, Government and Military wages follow appropriated public payroll into Checking with 6% withholding; a completed case does not generate an unfunded bounty. Each successful duty grants a working +3 approval, with authored milestones adding a configured +5 to +10. Repeating an easy duty can build trust but cannot skip milestones or rank-specific responsibility.

Entry tasks are available to qualifying unaffiliated residents: police application and supervised lawful-interaction exercise; Union hall introduction, eligible work agreement and a supervised worker-support task; Mafia sponsor introduction and a business-service assignment; Government application and supervised records reconciliation; Military enlistment and supervised training/qualification. Entry tasks expose obligations before enrollment and do not grant command powers early. If the player's known record blocks police eligibility, the opportunity view identifies the relevant unresolved legal/disciplinary blocker and any supported resolution path; no requirement for a secret perfect lifetime record.

Each tier's position is a data record with incumbent/capacity and appointing authority. The Paradiso authored sequence provides a legitimate vacancy when its prerequisites are met, through an approved new post, reassignment, retirement or leadership resolution. It must not delete an NPC merely to make room. NPC promotion uses equivalent systemic milestone evidence under [§4.12.4](#sec-4-12-4), with the same thresholds and permission checks. Leadership changes obey [§4.9.3](#sec-4-9-3), including protected story reservations and authorized succession.

<a id="sec-4-7-9"></a>
#### 4.7.9. Government faction, executive authority and election

**Canonical structure:** Government is the fourth formal faction. President is its single highest rank and Agent its entry rank. Vice President is immediately below President. The Government owns public assets through institutional records; the President neither owns the treasury nor automatically commands individual police or soldiers. Police command remains with the Chief of Police; Military command remains with the General. Executive priorities and appropriations pass through their authorized command and budget interfaces. Independent courts and a general political simulator are outside Paradiso; existing evidence, case, custody and recovery contracts remain authoritative.

| Tier | Rank | Initial NPC positions | Gross wage per completed 25.6-normal-active-minute shift | Authorized work |
|---|---|---:|---:|---|
| 1 | Agent | 3 | $200 | Records, inspections with consent/access, supply and public-service assignments; no independent command. |
| 2 | Senior Agent | 1 | $250 | Administrative review, scoped investigations and contract preparation; no police powers. |
| 3 | Director | 1 | $300 | Coordinate up to two eligible officials and approve routine allocated commitments. |
| 4 | Vice President | 1 | $400 | Coordinate up to four officials, review departmental proposals and act on explicitly delegated executive duties. |
| 5 | President | 1 | $500 | Up to six direct orders, public priorities, executive appointments, authorized budget decisions and emergency policy. |

Government duty loop: apply at the public records desk, complete supervised entry assignment, work funded shifts, review receipts, perform inspections, resolve documented administrative discrepancies, submit funded procurement or improvement proposals, progress through the common gates and contest the authored election. Required repeatable duties: records reconciliation, public supply verification and service-budget review. Each completed shift is one funded employment segment; task completion alone does not mint a separate reward. Government staff use the ordinary 09:00–17:00 administrative counter schedule; emergency authorization and duty fallback remain available 24 hours. The initial seven positions can be filled by eligible residents through authored retirement/reassignment or vacancies; player appointment replaces an incumbent or fills a vacant position without deleting the incumbent resident. Authored entry and progression make a vacancy available when prerequisites are met. A person vacating public employment keeps private property, history and lawful funds.

**Executive controls:** President may approve prospective budget allocations, appoint eligible personnel, issue scoped service priorities, approve funded public contracts and review lawful administrative investigations. Vice President acts on a recorded delegation, or as acting executive during an unavailable President; this does not confer permanent tier 5. A Director prepares budgets and reviews their own department. Agent and Senior Agent may access only assigned records. Procurement and spending require actual stock/funds, purpose scope, current approvals and a second eligible nonconflicted approver for self-benefiting transactions; conflicting decisions are declined or delegated. A public improvement scenario funds one supply delivery and installation/repair of an existing public service object using actual worker time and inventory. No structural construction simulator is introduced. Government cannot set guilt, erase warrants, grant immunity, withdraw treasury funds personally, commandeer private property, change canonical taxes or override mandatory emergency response. Corruption uses actual evidence and ordinary misconduct/case rules; an administrative finding is not a conviction. An authorized suspension or removal revokes executive permissions and preserves evidence, assets and history. Death, removal or resignation creates a vacancy and acting authority, not automatic permanent promotion.

**Authored presidential election:** The player must hold active Vice President, satisfy tier-5 gates (15 successful duties, approval at least 65, leadership milestone, no blocking sanction), and accept an election offer. Exactly one eligible NPC opponent is assigned from authored Government succession content, qualified for the same office by current or previous authorized Vice President service and the equivalent tier-5 gates; the incumbent President may qualify. NPC qualification and identity are persisted. The NPC need not occupy the single current Vice President post; its milestone evidence may be the equivalent systemic achievements under [§4.12.4](#sec-4-12-4) rather than replayed player missions. The election has three authored objectives: publish a reconciled public budget proposal, complete a funded public improvement, and participate in a public review with the opponent. Both candidates must have their own recorded proposals and public conduct. Use five authored eligible civilian electors selected by stable resident ID from living willing civilian residents with valid public knowledge; reserve them for the election, with alternate electors selected in the same deterministic order if needed before voting. For each elector score each candidate by directional affinity (−100 to +100) plus 10 for a verified reconciled proposal, 10 for a completed verified public improvement and minus 20 for a known substantiated unresolved administrative misconduct finding; private facts do not count. Each elector votes for the higher score; ties go to the NPC opponent. Persist elector knowledge/score snapshots and ballots once at the election event. Three or more votes wins. The player will be able to inspect public objectives, eligibility and final vote totals, not hidden private affinity. If the player loses, retain Vice President and allow a fresh authored contest after seven world days with new eligibility and knowledge snapshots; no reroll on reload. An incumbent President agrees to the authored contest and relinquishes office only on a valid winner's appointment; the losing player is not demoted merely for losing. If an incumbent is removed/unavailable before resolution, acting executive covers duties and the election resolves only with valid candidates and electors; otherwise cancel and reoffer. On victory atomically transfer the unique President position, revoke old executive grants, record the incumbent's retirement/reassignment, release reservations and update authority. No recurring term limit or general election cycle. No violent shortcut or self-appointment grants presidency. The President serves until resignation, authorized removal or permanent death; player recovery is not permanent death.

Government and Military employment uses funded Checking payroll, 6% income withholding, no Union adjustment due to the approved membership restrictions. No changes to Savings, cash limits, tax rates or retail tender.

<a id="sec-4-7-10"></a>
#### 4.7.10. Military service, roster, recruitment and weekly replacement

**Canonical structure:** The Military is a separately joinable Government service, not a formal faction. It uses the existing membership, rank, reputation, mission and order services with a service-kind discriminator. Enlistment never grants Government Agent rank. Government, Military and Law Enforcement are mutually exclusive active or suspended careers; all prohibit formal Union/Mafia membership. Soldiers have ordinary personal property, relationships, needs, personality, salary, duty schedule, qualifications and actual equipment. No soldier is an anonymous reinforcement token.

| Tier | Rank | Authorized posts | Gross wage per 25.6-normal-active-minute shift |
|---|---|---:|---:|
| 1 | Private | 32 | $180 |
| 2 | Corporal | 10 | $220 |
| 3 | Sergeant | 5 | $260 |
| 4 | Captain | 2 | $320 |
| 5 | General | 1 | $400 |
| Total | | 50 | $10,300 per one shift each |

The 50 authorized positions include the player when enlisted; the player is never a 51st soldier. The initial roster has 50 living NPC personnel. Every post has a stable ID, rank, incumbent or vacancy, assignment state and eligibility. An occupied post counts even if its soldier is injured, suspended, on leave or otherwise unavailable. Permanent NPC death, resignation, dismissal or authorized reassignment out of service vacates a post; injury alone does not. Player death follows existing recovery and custody rules and does not permanently kill the persistent player; suspend readiness during recovery and apply ordinary disciplinary rules if applicable. Promotion moves a person between actual posts in one commit; a leadership handover reassigns or retires the incumbent. The player will be able to enter a vacant Private post between Sundays; when all posts are occupied the authored enlistment exercise can arrange a willing NPC retirement into civilian life before acceptance. Never force a retirement or add a 51st post. The authored progression path reserves a legitimate vacancy at each promotion, and retired NPCs remain persistent. A higher-rank vacancy may be filled by qualified promotion or by a qualified declared incoming service member, never an automatic player promotion. General appointment requires the common tier-5 gates and Government approval by a nonconflicted executive; acting Captain covers command if needed without acquiring permanent General rank.

**Sunday 06:00 replacement event:** Use the persistent world weekday clock with Monday 00:00 epoch. At each Sunday 06:00 process one intake batch keyed by world week index. At equal timestamps process committed deaths, departures and recruitment before intake reservation, then stable post ID. Fill each empty authorized post from an already accepted willing qualified local applicant first; otherwise reserve one funded qualified off-island arrival only if PopulationAdmission has a free island slot. Local transfer keeps the resident ID and existing assets, and issues only actual authorized equipment. External arrival records a unique identity, declared source, post, contract, arrival time, equipment source and funding receipt. No dead identity is reused, no occupied post receives a replacement and nobody is admitted as a 501st person. A retiree remaining on the island frees a Military post but no population slot; a qualified local recruit may fill it without increasing the population.

Process supported sleep/custody advancement chronologically once per crossed Sunday, never from offline real time. Technical failure retains the pending receipt for idempotent retry; a capacity/eligibility deferral stays an explicitly vacant post for the next intake or valid local enlistment, not an infinite technical retry. Scenario funding and external candidate configuration must support up to 50 vacant posts, but actual admission remains capacity-checked. Death-created slots reserved by the Sunday plan cannot also be claimed by civilian arrivals. Process the Military batch before the civilian arrival batch at the same boundary. The terminal is a pedestrian arrival anchor. Sunday restores the roster toward 50 as qualified recruitment and capacity permit; it never guarantees new residents despite a full island.

**Service duties and progression:** Enlist at the Military Base through a supervised training exercise and explicit employment/service acceptance. Routine work includes base security, equipment inventory/inspection, funded supply delivery, physical training, supervised exercises and public emergency assistance. Assignments have real time, participants, resource requirements and outcomes. Military service remains viable without any six-star event. Privates and Corporals have no independent command; Sergeants coordinate up to two direct orders, Captains four, General six. Dispatcher-owned incident assignments and subordinate chains are distinct from the personal direct-order cap. Training, qualifications, issued garments and protective equipment use shared systems; Military Uniform is an equipment-driven olive field-clothing preset with compatible boots, rank insignia and separately issued protective gear, not a cosmetic permission. The armory records issued instances and return/repair/consumption; no infinite ammunition or inventory. Personnel may use barracks beds, wardrobe and assigned storage through service access; departure revokes service access and preserves private possessions through reclaim storage. Military members have no ordinary police search, fine, booking or independent arrest powers. Emergency support is authorized only under [§4.19.8.5](#sec-4-19-8-5); ordinary civilian law remains applicable. Public misconduct is recorded and reviewed through existing systems.

**Readiness and funding:** Initial normal duty is one 25.6-normal-active-minute funded shift per scheduled resident per world day, staggered to cover routine service and continuous emergency authorization. Reserve gross payroll for all authorized posts, including vacancies, to cover replacement arrivals; actual wages settle only for earned work. Extra authorized emergency work uses pre-budgeted shift/segment commitments at the same configured gross rate, not a bounty. Initial daily planning maximum is three 25.6-normal-active-minute shifts per public-service post (one routine and two emergency shifts); schedule coverage and recovery across available personnel. Partial earned segments use the existing cumulative whole-dollar wage settlement rule. At this maximum the Government/Military gross payroll planning ceiling is $37,050 per day, before police, civic, supplies and intake costs. Essential overtime commitments exceeding the planned daily maximum use the existing protected reserve and recorded funding need, never unfunded rewards or automatic new money. At full strength one shift per soldier costs $10,300 gross, $624 tax (32×$11 + 10×$13 + 5×$16 + 2×$19 + $24), $9,676 net. Seven Government officials cost $2,050 gross, $123 tax, $1,927 net per one shift each. Payroll taxes recirculate to the existing treasury. Preserve the v0.1.2 70% police/30% civic local-tax allocation; Government administration uses civic appropriations and Military receives a distinct scheduled off-island-funded appropriation from the public treasury. The existing three-day reserve includes all essential payroll, emergency commitments and the maximum Sunday intake equipment obligation in the daily maximum calculation. Budget line items specify rank payroll, authorized emergency segment count, essential supplies and actual equipment cost; initial reserve covers three times that maximum, with scheduled daily appropriation and prospective weekly review under [§4.6.5](#sec-4-6-5). No shortage-triggered funding, cash reward per casualty or deployment fee. Establish readiness from living roster, health, qualification, availability, funded assignment and actual equipment. Reserve staffing and emergency allocations are derived, never extra people.

<a id="sec-4-7-11"></a>
#### 4.7.11. Personal crews, companions and loyalty

A personal crew is a voluntary set of individual agreements, not a fifth formal faction or a player-founded institution. It coexists with the five careers and is available to unaffiliated players. Recruitment requires an introduced adult resident, affinity toward the recruiter ≥25, willingness, freedom to accept, feasible schedule, compatible duties and explicit terms. A former enemy additionally needs its material grievance resolved or explicitly acknowledged and a new accepted agreement; combat defeat never compels enrollment. Friendly volunteers can accept limited companionship without pay; professional bodyguards and work assignments require agreed funded pay from the player's actual cash/Checking or a separately authorized employer. No hidden shared wallet, rank, qualification or property access is granted.

Agreement records specify identity, consent, service scope, payment, hours, notice, permitted risk, equipment source, allowed communication, expiry/renewal and departure conditions. Membership of a public service prohibits illicit crew assignments and conflicting paid shifts; membership compatibility and recusal remain intact. A crew member can refuse, suspend or leave when unwilling, endangered beyond agreed risk, unavailable or unpaid. Declining is not automatically betrayal. Joining preserves all relationships, legal obligations, money, appearance and outside career.

The personal leadership track has three organizational-capacity stages, independent of faction rank and combat stats. Start at Organizer: roster cap three and one concurrently assigned personal companion. Coordinator unlocks after five successfully completed consensual crew objectives on at least three world days, with all assessed crew wages paid and no unresolved confirmed broken crew promise: roster cap five, two simultaneous personal assignments. Leader unlocks after twelve such objectives across at least seven world days, including one completed rescue/help objective and one coordinated delivery/guard objective with two participants: roster cap eight, three simultaneous personal assignments. Count each root outcome once; paid wage receipts are not additional successes. An explicit mentor conversation records the unlock; no automatic change to player affiliations or abilities.

Faction direct-order tier caps remain 0/0/2/4/6. Personal and faction tasks use separate authorization but one resident cannot occupy both assignments. Overall player-issued simultaneous direct orders across all memberships and personal crew are capped at six; personal assignments additionally obey their 1/2/3 stage cap. Dispatcher assignments remain institutionally owned and cannot be counted as personal followers to evade limits. A queued order requires its own available slot at activation. Required crews are drawn from the 500-person population; no extra followers outside the population account.

| Personal command family | Required behavior |
|---|---|
| Follow / accompany / withdraw | Willing participant, reachable route, schedule window and safe fallback; no teleport to player |
| Guard / bodyguard / escort | Defined person/area, lawful access, agreed risk, actual equipment and known threat; does not authorize arbitrary attacks |
| Deliver / procure / staff | Explicit owner permission, actual item/funds reservation, qualifications and valid employment where required |
| Train | Qualified willing trainer, scheduled time, supplied equipment and a supported grounded qualification outcome |
| Observe / infiltrate | A specific supported objective and access method; cover is an assignment, not incompatible formal membership or free access; observations remain scoped and illicit conduct can create evidence |
| Challenge / attack / defend | A supported conflict with informed consent, available resources and consequences; crimes remain crimes, public-duty commands require lawful authority, and protected story constraints apply |
| Rescue / assist | Known danger, feasible travel, medical/combat qualifications and actual consumables; never spawn a rescuer into a finishing animation |

Tasks use shared Orders/Tasks, cancel/failure rules and finite inventory. Objective results feed grounded NPC development and memories. Personal leadership progression is about organizing people, never creating an organization treasury, appointing a public official or seizing titles. A player crew may participate in eligible local-control operations through supported agreements but does not create a new territorial sovereign.

Loyalty derives from directional affinity, known promises, actual wages, grievances, values and current motivations. No duplicate universal loyalty meter replaces these records. Betrayal requires a known motive and material opportunity, not merely random chance because the player is vulnerable. Initial eligibility: unresolved serious betrayal/broken promise or unpaid agreed wages after one world day of notice, affinity ≤−25, and an authored scenario fitting the resident's knowledge and permitted behavior. Evaluate at most once per actor per world day with a saved .15 probability after eligibility; choose departure/refusal as the nonviolent fallback. At most one major crew betrayal island-wide per seven world days. An authored major betrayal may use stricter content predicates, never weaker consent/authority checks or invented theft. Betrayal does not force formal faction membership.

On betrayal, resignation or expiry, atomically release incompatible tasks, revoke only agreement-derived permissions and record the actual outcome. Recover issued assets through normal return or a recorded refusal/theft incident; never teleport possessions out of a resident's hands. Keep wages owed and private property intact. Reconciliation requires acknowledgment/resolution and fresh consent; no reload rerolls or automatic restoration of privileges. Training, rescues, paid help and mutual history can create a former adversary who remains recognizable as a long-term ally.

<a id="sec-4-7-12"></a>
#### 4.7.12. Italian Mafia Founding Scenario



The Italian Mafia has a headquarters and ten founding civilian residents within the civilian allocation in [§4.11](#sec-4-11): one Boss (Don Vito), one Underboss, two Capos, three Soldiers and three Associates. This is the starting roster, not a cap. Recruitment uses existing compatibility, consent, funded agreements and vacancies. Don Vito has an authored personality, protected-character policy and succession sequence ([§4.9.3](#sec-4-9-3)); faction logic uses stable configured resident and headquarters IDs rather than literal names or coordinates. Recruitment changes membership, not resident count.

The Italian Mafia operates Lotteria Italiana and eligible private gambling activities using [§4.21](#sec-4-21). Its ten founding residents remain part of the same population. Gambling assignments, operator funds, venue permissions and commercial ownership are independent records; rank alone never grants ownership or treasury access.

<a id="sec-4-7-13"></a>
#### 4.7.13. Government and Military Engineering Integration

Use the common command envelope and idempotency contract for ApplyGovernment, EnlistMilitary, PromoteService, DelegateExecutive, ApprovePublicCommitment, CommitElectionBallot, CommitElectionResult, AppointExecutive, VacateMilitaryPost, ProcessSundayIntake, AuthorizeEmergency, AllocateMilitary and RecallMilitary. Validate membership compatibility, post vacancy, current revisions and funding atomically. Election result and office transition commit together, with one unique President incumbent. Intake reserves only vacant post IDs and funded equipment before committing resident creation, employment, post occupancy and declared arrival records. Process the same boundary only once, including after interrupted save/load. Dispatch shares one island-wide Military allocation set, reconciles roster eligibility and reserve ceiling before committing; it cannot create residents or change legal evidence. Use the existing equipment, transaction, authority, time, task, knowledge, mission and save services; no independent Military combat or banking engine. Integrate scoped Government and Military views into existing Town/Duty/Organization interfaces (no seventh phone app).

<a id="sec-4-8"></a>
### 4.8. Illicit Commodity Trading

**Subspecifications:** [Purpose and access](#sec-4-8-1) · [Six commodities and risk ordering](#sec-4-8-2) · [Dealers, stock and quotations](#sec-4-8-3) · [Buying minigame — supplier package negotiation](#sec-4-8-4) · [Selling minigame — timed customer order fulfillment](#sec-4-8-5) · [Shared transaction contract](#sec-4-8-6) · [Inventory, confiscation and cost basis](#sec-4-8-7) · [Events, progression and feedback](#sec-4-8-8) · [Implementation boundary](#sec-4-8-9)

<a id="sec-4-8-1"></a>
#### 4.8.1. Purpose and access

The market connects exploration, dealer relationships, faction influence, grid capacity, money, fluctuating prices and police consequences. Core loop: **Explore → Discover → Evaluate → Play the trade interaction → Confirm → Resolve → Reinvest.** Financial values and risk categories are configurable balance parameters. No production, preparation or real distribution simulation is required.

Unaffiliated residents can discover contacts and trade when those contacts accept them. Italian Mafia membership provides distinct introductions, tasks and permissions rather than exclusive access to physical actions. Union membership does not grant illicit trade access; members can discover contacts through ordinary independent relationships. Police can physically engage in illicit conduct without formal criminal membership and face misconduct if discovered. Group-funded trading requires separate explicit authorization; personal trades never silently access treasury funds.

<a id="sec-4-8-2"></a>
#### 4.8.2. Six commodities and risk ordering

**Commodity catalog.** Six canonical commodity definitions share four physical packaging tiers. Commodity severity and quantity severity are independent. Street-facing dialogue and trade interfaces use ordinary commodity names; police records use formal substance descriptions and distinguish suspected from confirmed identity.

| Commodity | Police description | Economic tier | Commodity risk | Tier I reference value | Base possession fine |
|---|---|---:|---:|---:|---:|
| Weed | Cannabis | $ | 1 | $25 | $25 |
| Pills | Controlled prescription medication | $$ | 2 | $50 | $50 |
| Acid | LSD | $$$ | 3 | $100 | $100 |
| Ecstasy | Suspected MDMA | $$$$ | 4 | $175 | $200 |
| Cocaine | Cocaine | $$$$$ | 5 | $300 | $400 |
| Heroin | Heroin | $$$$$$ | 6 | $500 | $800 |

**Packaging tiers.** Each tier defines an inclusive maximum capacity per physical object, not a second stack of packages. Weighted commodities store integer milligrams; counted commodities store integer pieces. Display grams, ounces or pounds for Weed as appropriate, grams for powdered commodities, and counts for tablets or tabs. The configured capacities below are Paradiso gameplay values. Pound and ounce labels use rounded metric equivalents (453.592 g and 28.350 g); the displayed weight always reflects the actual quantity.

| Commodity | I — Individual | II — Small | III — Bulk | IV — Maximum |
|---|---|---|---|---|
| Weed | Gram (1 g) | Ounce (28.350 g) | Half Pound (226.796 g) | Pound (453.592 g) |
| Pills | Pill (1) | Packet (5) | Bottle (20) | Case (40) |
| Acid | Tab (1) | Strip (5) | Sheet (20) | Bundle (40) |
| Ecstasy | Tablet (1) | Packet (5) | Bag (20) | Case (40) |
| Cocaine | Gram (1 g) | Baggie (5 g) | Package (20 g) | Brick (40 g) |
| Heroin | Gram (1 g) | Baggie (5 g) | Package (20 g) | Brick (40 g) |

| Packaging tier | Grid footprint | Physical presentation | Quantity-risk multiplier |
|---|---|---|---:|
| I | 1×1 | Individual piece or small packet | 1 |
| II | 1×1 | Small commodity-specific container | 2 |
| III | 2×1 | Larger bulk container | 4 |
| IV | 2×2 | Maximum-capacity parcel or case | 8 |

A nonempty object uses the smallest tier whose capacity accommodates its quantity. Partial packages display actual quantity, not the nominal full package weight/count. Each commodity requires four finished packaging models/icons (24 presentation variants across six definitions), with matching world pickup, inventory preview and handover presentation. No manual packaging station, production or mixing is required. Quantity changes drive packaging automatically under [§4.8.7](#sec-4-8-7).

**Reference valuation.** Full-package reference values are initial balance anchors in Paradiso dollars, calibrated to local living costs, progression and the physical cash limit. They are not guaranteed quotes or profits.

| Commodity | I | II | III | IV |
|---|---:|---:|---:|---:|
| Weed | $25 | $150 | $600 | $1,200 |
| Pills | $50 | $300 | $1,200 | $2,400 |
| Acid | $100 | $600 | $2,400 | $4,800 |
| Ecstasy | $175 | $1,050 | $4,200 | $8,400 |
| Cocaine | $300 | $1,800 | $5,400 | $8,500 |
| Heroin | $500 | $3,000 | $6,500 | $9,000 |

Calculate reference valuation from total quoted quantity, independent of its current package partition: interpolate between adjacent capacity/value anchors, including zero, and apply the Tier IV anchor to each complete maximum-capacity equivalent plus the interpolated remainder. Round once at quote total and apply bounded market modifiers under [§4.8.3](#sec-4-8-3). Positive valid quotes have a minimum value of $1. Repackaging alone does not realize income or reroll quotes. Actual transaction limits remain governed by physical cash, stock and grid capacity.

**Evidence and quantity severity.** Resolve the quantity tier from the aggregate discovered quantity of each commodity in the same incident, regardless of package count or inventory partition; quantities above the maximum remain Tier IV for categorical risk but retain their full measured quantity. Tier I represents small possession, Tier II elevated possession, Tier III bulk possession and Tier IV major bulk possession. These are internal Paradiso severity categories, not automatic criminal charges. Apply the quantity multiplier to the commodity risk for bounded observation/encounter evaluation only when relevant conduct or physical evidence is actually observable. Hidden inventory never becomes global NPC knowledge. Police reports record suspected/confirmed substance identity, measured weight or count, package count, evidence IDs, discovery grounds and supported offense. Bulk quantity may support suspicion of distribution; it does not establish a completed sale, guilt or a wanted level by itself.

For adjudicated possession, assess the base possession fine multiplied by the aggregate quantity-tier multiplier per commodity per incident, once. Preserve existing offense supersession and custody caps; distribution uses the same fine schedule plus its configured custody outcome. Quantity tier and commodity severity inform the configured O08/O19 response range; neither risk axis is a wanted-star count. No retroactive reassessment of resolved fines and no duplicate assessment from multiple evidence records.

<a id="sec-4-8-3"></a>
#### 4.8.3. Dealers, stock and quotations

Paradiso has three persistent dealers, one associated with the Italian Mafia and two independent contacts with distinct personal networks; unaffiliated players can earn introductions. Each dealer has a real resident ID, schedule, location/access state, inventory container, cash and Checking account references, quotes and relationship requirements. All six commodities must be available across the scenario; a single dealer need not stock all six. Include a route to each commodity without requiring mutually incompatible memberships.

All districts and at least two local-control areas share the faction-world model. Dealer availability follows schedules and actual stock; a map pin is not a promise that the resident is present or willing. Introduction records the known contact and usual location. Faction control can modify configured quotes/access only through valid communicated rules.

Generate positive integer quotes from the quantity/value curve in [§4.8.2](#sec-4-8-2), bounded local supply/demand, dealer relationship and faction modifiers, saved seeded variation and active events. Same-dealer buy/sell spread prevents immediate guaranteed arbitrage; designed cross-dealer opportunities can exist. Refresh once per in-game day initially. Persist refresh index and quote IDs so reopening a panel or loading cannot reroll. Price refresh never restocks items or money. Restocking uses actual import/transfer records and dealer budgets.

A quote snapshot lists commodity, unit price or package price, maximum quantity, validity, discount bounds and request identity. It remains fixed through the active interaction unless it expires. At commit revalidate stock, funds, permission and quote validity; if stale, show a refreshed offer for a new explicit confirmation. No silent repricing.

<a id="sec-4-8-4"></a>
#### 4.8.4. Buying minigame — supplier package negotiation

The buying GUI presents supplier stock, available quantity/price packages, player's available Pocket Cash, grid availability, a negotiation-budget display and the current proposed total. It is visually distinct from the selling order board. The player chooses a commodity, then evaluates packages with different quantities and bounded prices under a limited proposal budget.

Initial setup: three proposal tokens per NegotiationSession. The dealer offers three seeded package options reflecting its stock, relationship and quote bounds. Each submitted counterproposal selects a supported quantity/price band and consumes one token. Acceptance is resolved against the saved dealer threshold and relationship parameters; rejection preserves stock/money and reveals appropriate feedback. No free-text prices or unbounded discount accumulation. Reopening the same unfinished encounter restores its budget/result instead of rerolling. A configured world-time cooldown governs a genuinely new negotiation.

At least one ordinary listed offer must remain available at its quoted terms while stock, physical cash and access remain valid. The player will be able to accept an offered package without gambling on a better price. Exhausting proposals ends bargaining, not the ability to buy an existing valid standard offer. Package quantity must fit the destination, the buyer’s actual Pocket Cash and the seller’s receiving capacity. Every price uses cash only, with no bank-account switch.

Successful negotiation produces an accepted **offer**, not a completed purchase. Display exact weight/count, resulting physical packages, total, Pocket Cash as the required method, free space after purchase and quote expiry. Only Confirm submits the transaction. Cancel or challenge interruption transfers nothing. After a valid commit the player receives actual item lots and the dealer receives actual physical currency lots. Seeded thresholds and proposal outcomes are saved; a failed request cannot charge a token twice.

<a id="sec-4-8-5"></a>
#### 4.8.5. Selling minigame — timed customer order fulfillment

The selling GUI shows an order ticket, requested commodity/quantity, agreed unit prices, countdown, the player's eligible stock and an order tray. Initial challenge duration: 30 active seconds. The player selects/splits the exact requested weight or count from carried inventory and places package references into the requested order tray before the timer expires. Show the resulting package model and quantity on each tray entry. Tickets can request one or several supported commodities, but only quantities the buyer can fund and the player could supply at challenge creation.

The tray contains reservations/references; it does not remove goods from canonical inventory. A correct completed tray stops the challenge and opens an explicit sale confirmation. Incorrect items can be removed while time remains. A timeout or cancel releases reservations and sells nothing; no unexplained confiscation, partial payment or item destruction. Timing success does not mint a bonus. Payment is the displayed agreed total; performance influences completion and optional relationship/task credit, not hidden price changes.

The challenge reserves the player's offered units and a buyer funding claim within the interaction to prevent concurrent use, but final commit still validates ownership, balances, quote and capacity. Customers can buy only from stock actually carried and accessible; home storage is unavailable remotely. The transaction transfers actual currency lots from the buyer’s accessible carried cash to the player’s currency pocket or eligible carried container; both Pocket Cash projections update from the committed move. If the player's $10,000 cap would be exceeded, reject that order before the challenge and show the maximum payable quantity. No automatic Checking overflow. Buyer cash shortages cannot be paid from an invented account.

Accessibility can extend or remove the sales deadline; stock, price, request and all validation remain identical. Mission grading must recognize that setting without penalizing access to the trading progression loop.

<a id="sec-4-8-6"></a>
#### 4.8.6. Shared transaction contract

Both GUI flows use **discover/select → snapshot → challenge → accepted offer → confirm → validate → atomic commit → feedback**. Only the challenge mechanics differ. There is no second economic implementation. Both directions of illicit trade require actual Pocket Cash regardless of price. Neither Checking nor Savings can fund or receive these trades. Dealer operating accounts remain available for separately authorized lawful transactions but cannot substitute for physical settlement. Validate both parties’ carried-cash limits and any permitted stationary receiving container before offering/committing a trade.

Validate session/request ID, participants, current interaction access/range/state, quote and revisions, positive integer quantity in the commodity’s canonical measurement unit, reserved quantity, stock, legal transfer permissions within the game, resulting package footprints, payer funds and receiving capacity. Commit debit/credit, unit/cost-basis transfer, ownership/provenance, statistics event and task result together. Duplicate requests return the previous result without applying it again. Rejections leave all authoritative balances/items unchanged and explain the failed condition.

World attacks, restraint, participant death, leaving range or cancellation interrupt an uncommitted session. If the transaction already committed, keep it committed and resolve subsequent crime/combat separately. Police consequences are generated by observations, not by partially rolling back commerce. A pause on the confirmation screen cannot expire time; concurrent already-committed state changes still require revision validation on resume/confirm.

<a id="sec-4-8-7"></a>
#### 4.8.7. Inventory, confiscation and cost basis

Drugs use the common grid and stack rules ([§4.14](#sec-4-14)), including equipped bag sub-inventories. Each physical package is one inventory instance with a commodity ID, positive canonical quantity, derived packaging tier, footprint, model and cost/provenance lots. No independent drug capacity or secondary stack of full packages exists. Capacity depends on valid free cells and the four tier footprints. Safehouse and store containers have their own grids; access requires actual presence/authorization.

**Automatic conversion.** Merge compatible quantities of the same commodity within an authorized inventory operation. Fill the selected destination package up to its Tier IV cap; any excess remains in or creates separate packages with their own instance IDs and footprints. New acquisitions consolidate into compatible accessible destination packages in stable instance-ID order before allocating new packages. Splitting derives the smallest fitting tier for both resulting quantities. A package can never exceed its commodity’s maximum. Repacking, pickup, purchase, sale, handover and storage transfers preflight all resulting footprints and reservations, including rotation and released source cells. If the complete requested result cannot fit, reject atomically without moving goods or silently dropping overflow; show the capacity conflict. No remote consolidation across inaccessible containers. Refresh world/held meshes and grid icons from committed state, not from independent presentation counters.

Maintain identity/provenance compatibility, ownership authority and reservations when merging; evidence-custody items cannot merge through ordinary inventory operations. Physical handovers show the actual resulting package variant; the trade challenge reserves quantities without changing ownership until confirmation. Apply the same rules to NPCs and the player.

Keep cost-basis lots within stacks. Splitting/merging preserves total integer acquisition cost and original lot/provenance references; for a lot costing C dollars with Q original units, cumulative cost assigned to the first k units is R(C × k/Q); each split or sale receives the difference from the previous cumulative allocation. Persist original C, Q and consumed-unit count, so partitioning and reload never create or lose cost basis; use deterministic oldest-lot-first consumption when sold. A transfer is not a sale and never creates profit. Carried drugs are lost on death; arrest moves actual surviving units into evidence/forfeiture. Stored drugs persist unless a separate authorized search/seizure affects them. Loss events record value/cost separately from realized trading profit.

<a id="sec-4-8-8"></a>
#### 4.8.8. Events, progression and feedback

Required market events: one temporary demand modifier and one supply event fulfilled by actual delivered inventory. Events store ID, affected dealer/commodity, start/end times, seed/index and priority. Resolve overlapping price modifiers deterministically and clamp them. Event expiry restores quote rules, not past transactions. Messages and markers go only to discovered eligible contacts; no global exposure of hidden events.

Track purchases, sales, quantities, expenditure, gross revenue, realized profit, loss costs, discovered dealers, completed orders and relevant milestones. Progress comes from net profit, relationships, authored/repeatable assignments and broader economic goals. No extra trade currency or exclusive Role. Achievements consume persistent milestone IDs once; platform integration remains later work.

<a id="sec-4-8-9"></a>
#### 4.8.9. Implementation boundary

Required: all six commodities, four automatic physical packaging tiers per commodity, 24 presentation variants, three functioning contacts, both unique minigames, grid/bag/local storage integration, finite funding/stock, cash-only payment enforcement, quote refresh, two event types, evidence-based risk and quantity aggregation, confiscation, persistent statistics and task integration. Reuse Economy, Transaction, Inventory, Faction, Mission, Encounter, Notification and Save services. Static definitions are separate from runtime dealer/session/market state. Production mechanics, an autonomous global supply chain and a large dealer network are outside Paradiso scope.

<a id="sec-4-9"></a>
### 4.9. Living World, Faction Operations and Missions

For the Personality System, population presentation and recurring characters, see the separate specifications in Section 4.

**Subspecifications:** [One island, whether observed or not](#sec-4-9-1) · [Bounded faction operations](#sec-4-9-2) · [Protected characters, succession and continuity](#sec-4-9-3) · [Authored mission model](#sec-4-9-4) · [Objectives, rewards and retries](#sec-4-9-5) · [Required mission and encounter content](#sec-4-9-6) · [Initial promotion mission packets](#sec-4-9-7)

<a id="sec-4-9-1"></a>
#### 4.9.1. One island, whether observed or not

Residents work, shop, eat, rest, socialize, travel and pursue short goals while the player is elsewhere. They retain money, equipment, needs, relationships, knowledge and scheduled commitments. Visible simulation and offscreen simulation are two execution modes of the same state. Neither mode may grant free supplies, spend money twice or replace a resident to simplify streaming.

Near the player, tasks use physical movement, perception and interaction. Far away, scheduled stages can resolve abstractly after appropriate travel/work time with equivalent permission, stock and transaction checks. Streaming binds/unbinds presentation and transfers task execution ownership at a stable boundary. Never execute a scheduled pickup after its visible counterpart already moved the goods. Both modes use the Personality System ([§4.10](#sec-4-10)), including equivalent motivation recovery, goal eligibility, scoped observations and deterministic decisions.

The world is allowed to surprise the player, but important changes must be understandable. Known consequences can arrive through contacts, local news or visible conditions. Do not expose unknown offscreen events automatically. Eligible NPC leadership changes and larger local-control changes may proceed systemically under [§4.9.3](#sec-4-9-3); player milestones and explicitly protected story outcomes remain reserved. Personal knowledge determines when their consequences become visible.

<a id="sec-4-9-2"></a>
#### 4.9.2. Bounded faction operations

The selected hybrid includes routines and minor conflicts plus offscreen faction trade, recruitment, limited skirmishes and local-control changes, bounded labor disputes, collective employment activity and fiscal operations. Police, Union, Mafia, Government and Military operations use distinct authority predicates; do not turn labor representation into a territorial combat system. Independent opponents and contacts use ordinary resident records, not hidden replacement factions. Police enforcement does not award private territorial ownership. It permits systemic leadership turnover and bounded larger control changes, but excludes faction elimination or completion of the player's protected story milestones offscreen.

| Operation | Required preconditions | Persisted outcome |
|---|---|---|
| Supply/trade task | Budget, stock/source, carrier, route, destination access and capacity | Actual payment and inventory transfers, task result and observations. |
| Recruitment | Willing eligible resident, compatibility, vacancy and supported budget | Accepted membership/contract or explicit refusal; no generated person. |
| Guard/patrol | Authorized issuer, available NPC, permitted area and equipment | Task coverage, perception and resulting encounters. |
| Local skirmish | Hostile local interests, eligible Mafia/independent opponents or independently justified police response, available crews, event budget, no protected reservation conflict | Injuries/deaths for nonprotected actors, resource use, witnessed incidents and bounded control result. |
| Local control challenge | Supported contested marker, eligible Mafia and independent opponents or independently authorized police activity, cooldown and valid result; no Union territorial claim | One control-record change with asset/access/quote effects explicitly listed. |
| Labor dispute / representation | Known wage claim or workplace issue, eligible worker consent, assigned representative and employer access | Claim/dispute state, accepted agreement or refusal, authorized communication and funded settlement where applicable. |
| Collective action | Authorized Union coordination, consenting eligible participants, actual affected shifts, bounded duration | Changed task schedules, derived staffing/service coverage, negotiations and recorded resolution; no automatic asset transfer. |
| Fiscal settlement | Committed taxable transactions, actual treasury receipts, allocation policy, appropriations and reserve checks | Posted taxes, budget allocations, funded expenses and visible discretionary service conditions. |
| Government administrative review | Valid public assignment, scoped access, nonconflicted reviewer, actual records | Recorded findings and authorized budget/contract requests, not automatic legal guilt. |
| Military routine service | Available qualified post occupant, assigned duty and actual resources | Readiness, completed tasks, funded wage claims and equipment state. |

Fiscal and wage settlement follow their own transaction/schedule boundaries, not the autonomous faction-operation cap. The Union may negotiate with a Mafia-owned legitimate business without combining permissions or treasuries. A labor dispute is not automatically a police incident.

Initial scheduling interval: one in-game hour; at most one consequential autonomous operation per formal faction and one per Military service per interval. Scheduled payroll, election commits, Sunday arrivals and emergency dispatch are independent event types, not autonomous-operation slots. Keep every commissioned city/sheriff post staffed or explicitly vacant with a qualified replacement assignment, at least 300 living civilian/independent residents island-wide, accessible progression contacts or authorized successors, and all protected essential-service reserves. Limit autonomous permanent fatalities to one nonprotected resident per world day across all factions. A formal faction retains at least its leader and two active members during autonomous operations; the Military retains protected command continuity and follows its actual roster and Sunday replacement rule, not a guaranteed live headcount; an operation may not spend committed payroll or protected funds. Operations that would violate a floor defer or choose a nonlethal/withdrawal outcome before execution; do not resurrect a dead resident afterward. Cooldowns and risk budgets are persistent and cannot reset on reload.

Local control is a marker/rights record, not automatic ownership of every building or citizen in the area. A change can affect patrol preference, faction assignment access or bounded dealer quote modifiers. It does not seize private Checking, evict every resident or delete property ownership. The Mafia's commercial affiliation can coexist with a local-control marker only where the asset rules explicitly permit it. Show ownership, access and influence as separate fields.

No autonomous operation may eliminate a joinable faction or the Military service, promote the player, resolve a player leadership milestone or kill a story-protected major character. Eligible NPC leadership succession is permitted under [§4.9.3](#sec-4-9-3). Operations can set up a later player-facing mission. Nonprotected members may die, depart or be recruited, with persistent consequences and replacement only through actual recruitment/declared arrivals.

<a id="sec-4-9-3"></a>
#### 4.9.3. Protected characters, succession and continuity

Separate personal story protection, current mission reservations and institutional continuity. Important authored characters and sole critical progression contacts have explicit incapacitation/recovery protection until a valid successor or alternate can fulfill their remaining obligations. Leadership rank alone does not grant lifetime immunity or freeze its occupant in office. Don Vito retains his authored protection while his succession content requires him; once a validated alternate sequence exists, the office can change without deleting his identity or the player's progress. Protection is visible through recoverable/downed behavior; medical care consumes actual funded services. Never resurrect a committed death to restore a contact.

Eligible NPC leaders may retire, resign, be dismissed through authorized findings, win supported contests or replace an incapacitated incumbent through the office's succession policy. Public-service posts require qualified lawful appointments; Union leadership requires willing member support and its authorized handover/election; Mafia succession may use bounded contested outcomes; Military General requires Government approval. Government President replacement requires the existing election procedure adapted to two eligible NPC candidates, or a recorded lawful removal followed by that procedure. No recurring election calendar is added. An acting executive can cover duties while the election is pending, without acquiring the permanent rank. For NPC-only elections use the same five-elector knowledge and scoring rules; a score tie favors the incumbent if a candidate, otherwise the candidate with the lower stable ID. Player-election ties retain [§4.7.9](#sec-4-7-9)'s NPC-opponent rule.

The player retains authored progression, reputation and completed milestones after an NPC leadership change. Rebind unaccepted offers and future evaluations to an authorized successor; active reserved missions defer unrelated turnover until their bounded reservation ends. If the former leader's involvement is essential, use a defined alternate mission with equivalent gates rather than automatically completing or failing the player's milestone. No systemic turnover may trap a career permanently. Office vacancies may receive an acting contact with limited delegated permissions until a qualified appointment; acting service is not a free promotion.

A major leadership change has a seven-world-day cooldown per organization; one such change maximum island-wide per world day, counted inside that organization's hourly operation slot. Bounded contests still obey the one autonomous permanent fatality per world day limit and civilian/service floors. Results commit incumbent departure, successor eligibility, position assignment, access revocation, pending-task handoff and known notifications atomically. Former leaders remain living residents unless a valid death actually occurs. Private accounts, titles and possessions never transfer with office.

Larger local-control conflicts may affect at most two connected control markers per committed operation and one such operation per county per world day, each changed marker then cooling down for 48 world hours. Resolve each marker's actual defenders, costs and eligible interests before commitment; stage a multi-marker operation as one reserved result, without replaying its costs. Influence can change dealer conditions and organizational access explicitly attached to those markers. Public jurisdiction, resident citizenship, private ownership, lease and bank rights cannot be conquered. Preserve at least one reachable essential-service and progression route. Factions cannot be erased; retreat, negotiated handover or stalemate is the fallback when a result would violate continuity.

<a id="sec-4-9-4"></a>
#### 4.9.4. Authored mission model

Authored missions provide character, context, escalation and memorable objectives while using the world's real systems. They temporarily reserve necessary actors and locations against unrelated disruption. They do not reset the entire town or replace actual money and inventory with disconnected mission copies.

Mission lifecycle: **discovered → offered → accepted → staging → active → succeeded/failed/abandoned → settled**. An offer names known stakes, requirements and commitment. Staging validates participants, access, equipment requirements, funding and unresolved danger. Do not begin by deleting an existing pursuit or kidnapping an unavailable actor out of another active scene. If staging fails, explain the known blocker and retry/withdraw according to the mission definition.

A reservation names actor/location, mission, allowed activities, expiry/heartbeat and release conditions. Routine unrelated operations defer or reroute; reserved actors do not simultaneously accept work elsewhere. Required props/resources are reserved from actual stock or an explicit mission supply budget. Reservations cannot create property ownership or legal immunity. A mission can script an incident, but it must create the shared incident/evidence records rather than set unrelated stars directly.

During a mission, unrelated ambient events are restricted inside the reserved scene. The player's deliberate aggression, theft or abandonment can still fail/change it under authored rules. A mission must define interruption handling for participant incapacitation, player death, custody, relevant item loss and leaving the allowed area. Failure releases reservations, cancels unsupported tasks and preserves already committed world consequences.

<a id="sec-4-9-5"></a>
#### 4.9.5. Objectives, rewards and retries

Objectives consume authoritative events: item delivered to a specific container, witness spoken to, case resolved, location reached, operation completed or lawful suspect booked. UI completion is not proof of success. Each objective has stable ID, prerequisites, target references, progress state and success/failure conditions. Repeated observations cannot award progress twice.

Rewards reference real payer/budget and item sources, destination accounts and any reputation/qualification/promotion eligibility changes. A milestone success may make the player eligible for promotion but the promotion still validates vacancy and authorization. Settlement is atomic and idempotent. Insufficient budget records the promised unpaid claim instead of inventing money. Authored story item grants use explicit scenario/import/mission-budget sources.

Initial retry policy: free-roam missions can be reoffered after failure if their participants/resources remain valid; no rewind of ordinary consequences. A supported cinematic checkpoint can restore a whole saved world snapshot, including accounts, inventory, cases, reputation and reservations. Never reset only mission enemies while retaining collected loot and payouts. Do not force every mission into a complex branching plot; controlled staging is the chosen design. Where the supporting systems permit alternatives, accept any valid method of reaching the authored outcome. Avoid prescribed routes, arbitrary interaction order and failure for harmless deviations. Keep deliberate staging, meaningful failure conditions and consequences. Use ambient routines to establish normal life, systemic encounters to create situations and authored missions to provide distinctive character moments.

<a id="sec-4-9-6"></a>
#### 4.9.6. Required mission and encounter content

Paradiso requires a player-skippable arrival/tutorial sequence, one repeatable independent job, one legitimate business task, one qualified medical task, one early Focus training opportunity, one scored on-foot course/assignment, entry content for all five careers, four promotion milestones per career and a valid tier-5 succession/leadership resolution (including the presidential election). The tier-4-to-5 milestone may contain the succession resolution; do not duplicate it merely to inflate mission count.

Provide repeatable faction duties appropriate to rank, a shared workplace encounter with unpaid wages, Union representation, a funded business intervention that the player may accept or decline and police involvement only if an independently reported offense occurs, a bounded control-change encounter, two custody escape opportunities (one per facility), facility work in both custody facilities, market-event notifications and an evidence-based trade-risk encounter. Missions may share mechanics and spaces but need concrete objectives, valid participants, funding, failure handling and meaningful outcomes. Content definitions must identify the supporting systems so no bespoke mission bypasses the shared design.

<a id="sec-4-9-7"></a>
#### 4.9.7. Initial promotion mission packets

The following compact content plan makes each promotion implementable. Titles are working names. Dialogue, final scene direction and art can evolve while preserving the objectives, systems and outcomes. Every mission also checks the cumulative gates in [§4.7.8](#sec-4-7-8). Completion below grants promotion eligibility; the authorized appointment commits rank afterward.

| Organization / promotion | Mission and concrete success condition | Key failure / authority outcome |
|---|---|---|
| Police 1→2 | **First Response:** accompany a supervisor, obtain a valid witness report, distinguish the seeded innocent resident from the supported suspect, and complete the supervisor-authorized booking. | Unsupported arrest or missing evidence fails the qualification; success permits independent qualified officer duties. |
| Police 2→3 | **Two Calls:** resolve one valid case personally while directing an assigned trainee through a temporary supervised task grant on a second routine call. | Invalid detention or abandonment of the assigned trainee fails; success demonstrates eligibility to command two officers. |
| Police 3→4 | **District Search:** assign two available officers to known search sectors, locate a supported suspect through observations, and conclude lawful surrender/arrest within the funded operation. | Hidden-position shortcuts are unavailable; misconduct or lost operation control fails; success opens deputy budget/case allocation. |
| Police 4→5 | **Change of Command:** resolve a high-priority case, submit the recorded outcome for administrative review, and accept appointment following the incumbent's authored retirement/reassignment. | Review rejects unresolved serious misconduct; incumbent exits the position, not existence; Chief authority transfers after appointment. |
| Union 1→2 | **An Honest Day's Work:** establish a documented unpaid-wage claim with a consenting worker, speak with the employer and obtain a valid funded settlement or accepted enforceable repayment agreement. | Unsupported claim, forged authority or invalid transfer fails; success establishes Shop Steward eligibility. |
| Union 2→3 | **Terms and Conditions:** represent willing workers and reach an accepted, funded employment agreement with management; demonstrate the approved wage treatment. | Unfunded promises, unauthorized commitments or absent consent do not satisfy the objective; success establishes Business Agent eligibility. |
| Union 3→4 | **Everybody Walks:** coordinate two eligible representatives through a bounded dispute; willing participants may withdraw from scheduled shifts, with actual coverage effects; resolve through an accepted agreement or recorded voluntary return. | Compulsory participation or unsupported settlement fails; success demonstrates deputy coordination. |
| Union 4→5 | **The People's Business:** resolve the incumbent's authored leadership conflict through documented member support and an authorized appointment, election or handover. | Invalid support, dual executive conflict or absent vacancy prevents appointment; success transfers the single Union presidency without resetting assets or members. |
| Mafia 1→2 | **A Favor for a Friend:** satisfy a sponsor's business-service request with actual stock/payment and a completed delivery. | Missing funds/goods or betrayal fails; success earns operational trust. |
| Mafia 2→3 | **Family Business:** complete an organization-owned storefront shift, reconcile stock/sales and pay an approved worker through a temporary supervised management grant. | Unexplained loss or unauthorized withdrawal fails; success permits management of an allocated interest and crew. |
| Mafia 3→4 | **The Cost of Loyalty:** direct a small crew to guard a scheduled funded delivery and fulfill its commercial contract during an authored rival interruption. | Failure to deliver or loss of required goods fails; success demonstrates commercial coordination. |
| Mafia 4→5 | **A Seat at the Table:** resolve an internal obligation dispute through authored meetings/objectives, then complete approved succession or a player-chosen contested removal scenario. | Unsupported self-appointment fails; recorded incumbent transition and organization approval authorize treasury/asset leadership. |
| Government 1→2 | **Public Record:** reconcile a treasury receipt with its committed source, document one discrepancy and submit a valid correction request. | Fabricated evidence or unauthorized posting fails; success grants Senior Agent eligibility. |
| Government 2→3 | **Public Contract:** prepare and complete a funded public supply contract with delivery and receipt reconciliation. | Self-approval, missing stock or overspend fails; success grants Director eligibility. |
| Government 3→4 | **Public Responsibility:** coordinate two eligible officials to review a department budget and complete an approved public-service improvement. | Unfunded commitment or conflicting approval fails; success grants Vice President eligibility. |
| Government 4→5 | **The Island's Choice:** meet the eligibility gates, complete the authored election objectives and win the recorded vote under [§4.7.9](#sec-4-7-9). | Loss retains Vice President; invalid vote or appointment cannot grant authority. |
| Military 1→2 | **Ready for Duty:** complete qualification, inventory inspection and supervised duty assignment. | Missing qualification or unreturned issued equipment blocks success; Corporal eligibility. |
| Military 2→3 | **Accountable Team:** supervise two eligible personnel in a funded training and supply exercise, reconcile issued equipment. | Missing consent/authority or invalid resource settlement fails; Sergeant eligibility. |
| Military 3→4 | **Service Readiness:** coordinate a routine readiness review and a public emergency-assistance exercise with valid personnel and supplies. | Double assignment or unsupported completion fails; Captain eligibility. |
| Military 4→5 | **Continuity of Command:** complete a funded readiness plan, reconcile roster and budget, and receive authorized appointment after incumbent transition. | Unresolved misconduct, absent vacancy or invalid appointment fails; General authority transfers atomically. |

Temporary supervised grants apply only to named mission tasks and participants, expire at settlement and do not grant permanent next-tier powers. Shared mechanics are intentional; distinct sponsors, scene context, obligations and consequences give factions their identity. A mission definition must include its exact target IDs, quantities, payer/source, time limits, reservation policy and success/failure event filters before implementation acceptance. The world content pass supplies those concrete instances from the reusable packets above.

<a id="sec-4-10"></a>
### 4.10. Personality System

**Subspecifications:** [Purpose and required behavior](#sec-4-10-1) · [Identity, configuration and individual generation](#sec-4-10-2) · [Temperament and resident archetypes](#sec-4-10-3) · [Observable identity and KLASP descriptors](#sec-4-10-4) · [Perception, event impact and knowledge](#sec-4-10-5) · [Event fear and continuous fear profiles](#sec-4-10-6) · [Motivation slots, mood and directed state](#sec-4-10-7) · [Response selection and task execution](#sec-4-10-8) · [Human flee profile and contextual execution](#sec-4-10-9) · [Social interaction and escalation](#sec-4-10-10) · [Learning, memory and group influence](#sec-4-10-11) · [Schedules, needs and autonomy](#sec-4-10-12) · [Importance, simulation detail and performance](#sec-4-10-13) · [Personality service boundary](#sec-4-10-14) · [Personality Engineering Integration](#sec-4-10-15)

<a id="sec-4-10-1"></a>
#### 4.10.1. Purpose and required behavior

The Personality System is the shared resident decision layer for DarkProject. It determines how a resident interprets a perceived event, responds to another person, chooses between competing needs and obligations, and resumes life afterward. It is not an exclusive Role, a faction, a player stat tree or a separate economy. Every persistent NPC uses the same system, including leaders, clerks, independent offenders, Union members, police personnel, Government officials, Military personnel and residents in custody. Player-directed actions remain player-directed; the player shares the physical, relationship, knowledge and legal contracts without an autonomous controller overriding input.

**Approved direction:** authored personalities for important characters; reusable archetypes with seeded variation for ordinary residents; contextual KLASP descriptors replaced by known preferred names after introduction; stable core temperament with bounded learned tendencies and authored major changes; gradual social escalation with immediate responses to significant threats; full motivational autonomy near the player and for important residents, with equivalent simplified offscreen decisions.

**Catalog contract:** DarkProject defines 19 temperament profiles, eight combat policies, four bravery levels, two event fear profiles, four continuous fear controllers, 18 active motivation channels and context-filtered human flee variants. These are versioned game configuration, with original names, semantics, algorithms and assets. Validation requires every profile and channel to affect a supported resident decision or presentation.

<a id="sec-4-10-2"></a>
#### 4.10.2. Identity, configuration and individual generation

A resident's stable identity references a PersonalityDefinition. That definition composes independently reusable records, rather than duplicating a complete controller for each job or character.

| Configuration | Responsibility |
|---|---|
| PersonalityDefinition | Stable personality ID, temperament, bravery, combat, event fear, continuous response, flee and social policy references; optional authored baseline/constraints. |
| Temperament | Baseline fight/flee dispositions, primary objective bias and bias strength. |
| Bravery | Response to perceived danger, injury, support, intimidation and loss of control. |
| Combat | Eligible tactical response preferences and skill/animation metadata; does not grant weapons, ammunition or authority. |
| Motivation | State channels, initial values, response mappings, decay and directed targets. |
| Flee | Contextual action weights and movement constraints. |
| Social policy | Personal space, acknowledgment, patience, response thresholds, dialogue and gesture eligibility. |
| Life policy | Goal weights, schedule flexibility, work/social preferences; references existing needs, agreements and ambitions. |
| Presentation | Observable descriptors, voice/gesture set and authored contextual lines; never a source of permissions. |

Employment, membership, qualification, household, housing status, legal identity, rank and equipment remain separate records. Changing jobs or joining a faction never rerolls core temperament. Training may change qualified capabilities and learned response tendencies; it does not grant automatic fear immunity. A clerk and an officer can share a temperament but have different duty, training and combat policies. A resident without housing has the same range of personalities as other residents.

Seed ordinary residents once using a stable world seed, resident ID and generator version. Choose among authored eligible definition weights. Persist the resolved references and sampled modifiers. Initial configuration: independently sample a bounded offset of ±0.05 for nonzero fight/flee dispositions, ±0.10 for social tolerance and decision response scales; preserve exact zero/one disposition endpoints unless an explicit authored override allows variation. Apply offsets at evaluation, not by altering shared definitions. Store authored overrides and selected assets for leaders, critical contacts and other important residents; procedural variation is implemented and applies to an authored field only when explicitly enabled. No random changes on streaming, reload, clothing changes or encounter retries. The same seed and generator version must produce the same individual.

<a id="sec-4-10-3"></a>
#### 4.10.3. Temperament and resident archetypes

Maintain 19 distinct DarkProject temperament records T01–T19. Each combines flee/fight dispositions with an objective bias applied only to a feasible objective under [§4.10.8](#sec-4-10-8). The bias is a priority adjustment, not a probability or permission.

| ID | Temperament | Flee | Fight | Preferred objective | Utility bias |
|---|---|---:|---:|---|---:|
| T01 | Composed | 0 | 0 | Continue routine | .12 |
| T02 | Reserved | 0.50 | 0 | Withdraw / flee | .10 |
| T03 | Anxious | 0.60 | 0 | Seek help / report | .12 |
| T04 | Volatile | 0.35 | 0.50 | Discretionary confrontation | .15 |
| T05 | Steady | 0.35 | 0 | Address need / personal goal | .10 |
| T06 | Assertive | 0.35 | 0.10 | Engage / defuse | .12 |
| T07 | Resolute | 0 | 1 | Defend / authorized response | .15 |
| T08 | Pragmatic | 0.25 | 0 | Observe / acknowledge | .10 |
| T09 | Defiant | 0 | 0 | Discretionary confrontation | .12 |
| T10 | Protective | 0.35 | 0.25 | Defend / authorized response | .10 |
| T11 | Mediator | 0.35 | 0.25 | Engage / defuse | .15 |
| T12 | Dutiful | 0.35 | 0 | Continue routine | .15 |
| T13 | Unyielding | 0 | 1 | Defend / authorized response | .20 |
| T14 | Curious | 0.35 | 0 | Observe / acknowledge | .15 |
| T15 | Timid | 0.75 | 0 | Comply / surrender | .15 |
| T16 | Avoidant | 0.75 | 0 | Withdraw / flee | .18 |
| T17 | Cautious | 0.70 | 0 | Seek help / report | .10 |
| T18 | Patient | 0.35 | 0.05 | Engage / defuse | .08 |
| T19 | Guarded | 0.35 | 0.05 | Observe / acknowledge | .08 |

A zero fight disposition does not prohibit defense or authorized combat; a zero flee disposition does not prohibit retreat from an impossible task. Treat these as conditional influences on discretionary response selection, not percentages tested every frame. Distinguish initiating a confrontation, protecting oneself, accepting an authorized duty and executing combat. Police and other authorized combat policies may initiate eligible defense even at zero fight disposition.

| DarkProject definition | Temperament | Combat / bravery | Event fear | Example assignment (not a mandatory occupation mapping) |
|---|---|---|---|---|
| CivilianReserved | T02 | Timid / Ordinary | Default | Resident, worker, shopper |
| CivilianAnxious | T03 | Timid / Cautious | Default | Resident, visitor |
| CivilianAssertive | T06 | Assertive / Ordinary | Aggro | Resident, gym patron, guard candidate |
| CivilianVolatile | T04 | Assertive / Ordinary | Aggro | Independently authored or generated individual |
| ClerkTimid | T15 | Timid / Cautious | Default | Shopkeeper, cashier |
| ServiceReserved | T16 | Timid / Ordinary | Default | Cafe worker, attendant |
| ClerkCalm | T17 | Timid / Ordinary | Default | Shopkeeper, bank clerk |
| ClerkDefiant | T09 | Aggressive / Resolute | Aggro | Independently authored shopkeeper |
| CivilianSteady | T05 | Standard / Ordinary | Default | Resident, worker, supervisor |
| IndependentOffender | T08 | Criminal / Ordinary | Aggro | Eligible independently acting offender |
| FamilyOperative | T08 | Crew / Ordinary | Aggro | Authored Mafia operative; no automatic membership |
| OfficerSteady | T05 | Police / Trained | Default | Qualified officer |
| OfficerCautious | T02 | Police / Cautious | Default | Qualified officer |
| TacticalTrained | T07 | Tactical / Trained | Aggro | Qualified SWAT personnel; not military faction |
| ResidentConfined | T08 | Timid / Ordinary | Default | Authored resident in custody; incarceration itself never changes personality |

All 19 temperament profiles must be assigned to persistent residents in the Paradiso scenario. The archetypes above are reusable combinations, not mandatory occupation mappings; create additional authored variants for T01, T10–T14 and T18–T19. All five career leaders, dealer contacts and critical progression characters receive authored definitions, ambitions and routines. Include two residents sharing a descriptor with different temperaments, two descriptors sharing temperament, and two seeded individuals of one definition. Crew behavior, bravery and occupation remain independent.

Initial bravery factors (0–1): Cautious 0.20, Ordinary 0.45, Resolute 0.70, Trained 0.85. These factors are not skill scores. Combat policy may distinguish Timid (disengages more readily, basic defense), Standard, Assertive (higher eligible confrontation preference), Aggressive, Criminal, Crew, Police and Tactical. Configure task/stance preferences, confidence recovery, attack cadence/accuracy profile references, surrender/withdrawal criteria, group coordination, cover preference and allowed animation sets. Use [§4.18](#sec-4-18)'s actual weapon handling, injury, stamina, geometry and attack execution; no separate combat simulation or copied weapon stats. Behavioral combat policies include disarm intimidation, ending an interaction fight when the opponent flees, and melee style preferences (actual discipline proficiency belongs to the persistent melee combat profile in [§4.18.3](#sec-4-18-3)); implement these as independently configurable preferences and exit predicates, not new damage rules. Police and Tactical use validated response/dispatch tasks ([§4.19.8](#sec-4-19-8)) and may not choose unauthorized official actions because of temperament.

<a id="sec-4-10-4"></a>
#### 4.10.4. Observable identity and KLASP descriptors

Use one compact label at the existing lower-right KLASP prompt ([§4.13](#sec-4-13)). Resolve per observer and current observable context, not from internal personality or the resident's private record. Known preferred name (nickname) takes precedence after introduction or credible identification; formal authorized records retain legal name. Introductions are directional knowledge events, not universal discovery. If identification is uncertain, retain a descriptor; a changed outfit or mistaken identification must not reveal a hidden legal name.

| Priority when name is not known | Initial examples | Eligibility |
|---|---|---|
| Recognizable public duty/service | Police Officer, Cadet, Regional Tactical Officer, EMT, Shopkeeper, Cashier, Bank Teller, Security Guard, Prison Guard | Observable uniform/workstation/activity or communicated public identification; not a grant of authority. |
| Publicly known occupation/affiliation | Union Representative, Business Owner, Landlord, Worker | Credibly observed or communicated to the observer; no automatic disclosure of private Mafia membership or rank. |
| Current recognizable activity | Shopper, Jogger, Construction Worker, Diner, Visitor, Detainee | Actual visible activity/context; custody descriptor only when apparent. |
| Known social descriptor | Tourist, Local, Vagrant | Use only with authored/communicated evidence or recognizable context; do not infer housing status or visitor status from clothing alone. |
| Fallback | Resident, Person, Unidentified Person | No more specific supported descriptor. |

Choose deterministically by priority, confidence and stable tie-break; use hysteresis for temporary activity changes (two action seconds) to avoid text flicker. Immediate invalidation on death, loss of identity confidence or target change. Known labels may be wrong only when supported by the observer's recorded belief; allow correction without changing true identity. Off-duty officers are not automatically labeled Police Officer to strangers. A stolen uniform may create a plausible descriptive appearance but never an official capability. Internal temperament, motivation, faction approval, private job, case, hidden inventory and undisclosed criminal identity are never shown by ordinary focus. Armed targeting and social focus share identification rules. Localized descriptor keys, subtitle/name display and accessibility use the same resolved projection. No extra HUD meter or universal NPC dossier.

<a id="sec-4-10-5"></a>
#### 4.10.5. Perception, event impact and knowledge

Use a spatially indexed event bus and the existing perception/knowledge services. A stimulus names event ID, correlation/causation IDs, occurrence time, source/target if actually known, position/region, impact category, modality, extent and visibility scope. The world event can contain private facts; the delivered observation contains only perceived attributes, confidence, observation position/time, modality and source lineage. Resolve sight, hearing, obstruction, distance, attention, equipment and communication before delivering an observation. Sound-only incidents do not automatically identify a perpetrator. Deduplicate one event per resident/state and preserve source lineage when another observer reports the same incident. Distinct real impacts remain distinct. A continuous stimulus has one active source/controller ID; do not reapply its entry increment every perception tick.

| Initial impact mapping | Example perceived stimulus |
|---|---|
| LowImpact | Ordinary greeting, distant harmless activity; no automatic fear addition. |
| MediumLowImpact | Unexpected close disturbance, minor collision, ambiguous alarming noise. |
| MediumImpact | Clearly observed altercation, direct credible threat or nearby injury. |
| MediumHighImpact | Serious visible danger or significant nearby violence. |
| HighImpact | Immediate severe danger or a major nearby destructive incident. |

Impact is the resident's perceived intensity, not offense category, wanted stars or hidden player intent. Event definitions specify eligible modalities, intensity thresholds and response effects; sight/hearing can lead to different observations. The Law service separately establishes incidents and grounds. NPCs do not read raw player input, unobserved aim direction, private inventories or world ground truth. A social focus may increase simulation priority but only visible gaze, proximity or a communicated intent changes another resident's social state.

<a id="sec-4-10-6"></a>
#### 4.10.6. Event fear and continuous fear profiles

Use the following DarkProject event fear curves. Each row defines piecewise linear knots `(distance in meters, increment)` for normalized fear. LowImpact contributes zero event fear but may affect social state. Distances beyond 100 meters contribute zero. Interpolate linearly and apply confidence before clamping.

| Impact | Default knots | Aggro knots |
|---|---|---|
| High | (0,.90), (20,.60), (60,.30), (100,0) | (0,.60), (20,.30), (60,.15), (100,0) |
| MediumHigh | (0,.70), (20,.40), (60,.20), (100,0) | (0,.45), (20,.20), (60,.10), (100,0) |
| Medium | (0,.50), (20,.30), (60,.10), (100,0) | (0,.35), (20,.10), (60,.05), (100,0) |
| MediumLow | (0,.25), (20,.15), (60,.05), (100,0) | (0,.20), (20,.10), (100,0) |
| Low | No bands | No bands |

Initial event update: `fear = clamp(fear + interpolate(profile, impact, distance) × observationConfidence, 0, 1)`. Use the perceived distance at observation, not a hidden current target position. Obstruction and sensory reach are resolved before this update. Do not add another generic fear increment for the same event; independent social effects may update different channels. For example at 20 meters and confidence 1, a High event contributes .60 for Default and .30 for Aggro. At 40 meters the increments are .45 and .225. Saturation never creates a new observation or legal ground.

Continuous controllers are independent of event pulses. The four named configurations use rates per action simulation second.

| Parameter | NoIncrementConstantDecay | Low | Medium | High |
|---|---:|---:|---:|---:|
| Priority | 0 | 0 | 1 | 2 |
| Min | 0 | 0 | 0 | 0 |
| Max | 1 | .5 | .75 | 1 |
| InitIncrement | 0 | .05 | .2 | .2 |
| MaxIncRate | 0 | 0 | 1 | 1 |
| MaxIncRateDistance | 0 | 0 | 2 | 5 |
| ZeroRateDistance | 0 | 0 | 5 | 20 |
| MaxDecRate | 0 | 1 | 1 | .2 |
| MaxDecRateDistance | 0 | 0 | 30 | 50 |
| ModulateDecRateByCurrentState | No | No | Yes | Yes |
| ApplyDecay | Yes | No | No | No |

Initial controller selection: each perceived continuing threat registers a controller by severity and source; select highest priority, then greatest eligible pressure, then stable source ID. Low covers minor continuing concern, Medium credible ongoing danger, High immediate severe danger. NoIncrementConstantDecay is the fallback when no continuing source is valid. Apply InitIncrement once on source episode entry if no equivalent event pulse was already applied; retain entry receipt through profile transitions/streaming. Continuous rise is maximum at or below MaxIncRateDistance and falls linearly to zero at ZeroRateDistance. For Medium/High, decay rises linearly from zero at ZeroRateDistance to MaxDecRate at MaxDecRateDistance, multiplied by current normalized fear where modulation is enabled; Low has no rise and uses its constant decay when its concern is no longer immediate. Do not divide by a zero-width band; for zero distances use the explicit constant rule. For an active controller cap only its positive contribution at Max (never reduce existing higher fear merely on entry). Resolve one controller update per interval, then clamp to [0,1]. When fallback is selected, apply the slot 9 recovery policy after its quiet delay. Do not run the fallback decay simultaneously with an active controller. Expire uncertain last-known sources through recorded observation TTL; they may sustain concern but not exact target tracking. Persistent fear can outlast the event.

<a id="sec-4-10-7"></a>
#### 4.10.7. Motivation slots, mood and directed state

Maintain 18 active normalized motivation channels per NPC. All values are clamped to [0,1]. Directed channels use the known subject ID or anonymous observation key; the aggregate is the maximum of eligible entries. Every channel has a deterministic trigger and decision consumer. The default is zero unless specified.

| Slot | Channel | Baseline | Decay / action second | Quiet delay (seconds) | Update trigger and consumer |
|---|---|---:|---:|---:|---|
| 1 | Readiness | Seeded .4–.6 | .05 | 2 | Completed rest +.10; startle −.10; routine utility |
| 2 | Threat alert (directed) | 0 | .10 | 2 | Valid ongoing threat +.20 on entry or meaningful escalation; observe/defend |
| 3 | Concern (directed) | 0 | .10 | 2 | Observed injury or distress +.25; seek help/defuse |
| 4 | Startle | 0 | .03 | 1 | Medium or greater perceived event +.20; observe |
| 5 | Work drive | 0 | .0003 | 10 | Due paid assignment +.30 once per shift; successful completion −.30; routine |
| 6 | Social drive | 0 | .0003 | 10 | Each world hour without a meaningful social interaction +.10; completed interaction −.25; engage |
| 7 | Curiosity | 0 | .05 | 5 | Newly discovered reachable activity or object +.20 once per discovery; observe |
| 8 | Anger (directed) | 0 | .10 | 2 | Antagonize +.10; observed intentional harm +.30; confrontation |
| 9 | General fear | 0 | .033 | 1.5 | Event/continuous curves ([§4.10.6](#sec-4-10-6)); flee/defend/comply |
| 10 | Attention (directed) | 0 | .10 | 2 | Credible new observation +.20; observe |
| 11 | Grievance (directed) | 0 | .004 | 120 | Confirmed broken agreement or betrayal +.30; confrontation/defuse |
| 12 | Irritation | 0 | .025 | 10 | Personal-space and social events ([§4.10.10](#sec-4-10-10)); escalation |
| 13 | Suspicion (directed) | 0 | .01 | 25 | Credible ambiguous concerning observation +.15; observe/report |
| 14 | Residual stress | 0 | .01 | 25 | MediumHigh/High event +.20; withdrawal/rest |
| 15 | Recreation drive | 0 | .0003 | 10 | Each two world hours without leisure +.10; completed recreation −.35; choose hobby/activity |
| 16 | Affection (directed) | 0 | .002 | 60 | Accepted mutually affectionate interaction +.20; pursue appropriate contact, support or date |
| 17 | Ambition drive | .30 | .0002 | 60 | Feasible personal goal discovered +.20; committed progress −.15; prioritize goal |
| 18 | Belonging (directed to known circle/contact) | 0 | .0003 | 10 | Meaningful invitation/shared group activity +.20; absence of group contact for one world day +.10 when circle exists; initiate group contact, completed contact −.25 |

Slot 11 entries directed toward the player decay at .003 per second after 180 quiet seconds; slot 12 encounters involving the player decay at .033 after 6 seconds. Other channels use the table. These affect NPC reactions to the player, not player control. For each channel use linear `moveToward(value, baseline, rate × eligibleElapsedSeconds)` after its quiet delay; integrate only elapsed time past the delay. Active slot 9 controllers take precedence over fallback decay. Record each trigger by event ID and channel; never apply it twice. Renewed stimuli require a meaningful change of at least .01 or a distinct event. Slot 1 returns to its saved baseline. Slot 11 at 1 reaches zero after 370 seconds ordinarily or 180 + 1/.003 seconds when directed toward the player. Time uses [§6.2.1](#sec-6-2-1) action simulation rules; sleep recovery uses equivalent normal-speed seconds (world-day fraction × 1,800) after outstanding encounter resolution. Durable needs, legal evidence, commitments and relationship history remain in their own services. Mood is derived; no duplicate authoritative relationship or psychology database.

<a id="sec-4-10-8"></a>
#### 4.10.8. Response selection and task execution

Pipeline: perceived observation or schedule/need change → motivation update → context snapshot → mandatory transition/permission checks → feasible objectives → utility selection → eligible weighted execution variant → task reservation → physical/abstract execution → committed outcome → scoped memory/relationship/knowledge updates → recovery or resume.

All normalized inputs are clamped [0,1]: F general fear, A directed anger, I irritation, B bravery, P effective flee disposition, Q effective fight disposition, S validated nearby ally support, D urgency of existing duty/goal, N strongest eligible unmet need, R informed relationship willingness. Unknown relationship input defaults to .5; absent ally support is zero. Duty comes from actual assignment and authority, not rank alone. Initial action-family scores:

| Objective | Utility before eligibility / commitment |
|---|---|
| Continue routine | .35 + .40D − .50F − .25I |
| Address need / personal goal | .15 + .70N − .50F |
| Observe / acknowledge | .25 + .35I + .20 suspicion − .40F |
| Engage / defuse | .20 + .30R + .20I − .35F − .20A |
| Discretionary confrontation | .10 + .30Q + .45A + .20I + .15S − .55F |
| Withdraw / flee | .10 + .65F + .30P + .20I − .25B |
| Seek help / report | .10 + .45F + .25 observed incident severity + .20R |
| Defend / authorized response | .15 + .35B + .30 observed immediate danger + .25D + .10S − .20F |
| Comply / surrender | .10 + .55F + .20 injury burden − .20B; require valid context |

Before clamping, add the temperament’s listed bias to its preferred feasible objective. Add .10 × slot 1 and .20 × slot 5 to Continue routine; .10 × slot 6 and .10 × slot 3 to Engage / defuse; .10 × (slot 4 + slot 7 + slot 10) to Observe / acknowledge; .10 × slot 2 to Defend / authorized response; .10 × slot 11 to Discretionary confrontation and subtract .10 × slot 11 from Engage / defuse; .10 × slot 14 to Withdraw / flee; .10 × slot 3 to Seek help / report. Slots 8, 9, 12 and 13 supply anger, fear, irritation and suspicion in the table. For slot 13 also add .10 × suspicion to Seek help / report, which still requires a reportable observation. Scores are relative priorities, not probabilities. Clamp scores to [0,1]; remove infeasible objectives before ranking. Critical downed/death/restraint, valid custody/surrender state, medical/safety interruptions and mandatory service/mission rules take precedence according to existing contracts. A valid dispatch task is considered as authorized duty and has its configured response floor; personality affects how it is performed and valid reassignment/refusal, not whether the department supplies mandatory service. Discretionary confrontation requires an actual social conflict and configured escalation threshold; defensive action requires an observed threat. Reporting requires a perceived reportable event and viable channel; lawful response requires independent grounds. A resident can physically choose supported misconduct via separate action paths and resulting incident rules; never disguise it as authority. NPCs will be able to decline a valid order with a reason and request alternative/reassignment. Ordinary duty, contracts and mission reservations cannot be silently abandoned or completed by a score; notify the owning service and resolve interruption.

Add .10 commitment bonus to eligible current goal; change only when a candidate exceeds current score by .05, unless invalidation/critical event requires immediate transition. Initial normal minimum commitment .75 action seconds. Resolve stable ties by configured priority and ID. Weighted variant draw uses saved resident/episode/decision serial; draw once at selection, not every frame. A failed reservation triggers a bounded retry (two alternatives per decision, then safe idle/replan); no reroll through save/load. Behavior tasks execute navigation, dialogue, animation and service commands, revalidate at commit and preserve progress/reservations per [§6.3.6](#sec-6-3-6). If a threat subsides, remain in recovery until fear below .20 for two action seconds and no continuing source; resume eligible suspended activity or replan if closed, expired or interrupted. No teleportation or automatic payout to restore routine.

<a id="sec-4-10-9"></a>
#### 4.10.9. Human flee profile and contextual execution

Use the following base weights for flee variants. Exclude ineligible methods before normalizing; the weights are conditional choice weights, not global probabilities.

| Variant | Base weight | Paradiso eligibility |
|---|---:|---|
| TakeVehicle | 10 | Disabled; reserved for later transport. |
| CrimeReport | 10 | Observed reportable event; eligible phone/contact/authorized channel, safe reachable reporting opportunity. |
| Cower | 1 | Valid stationary response, safe stance/space; no forced invulnerability. |
| RunAway | 1 | Reachable withdrawal destination. |
| InTraffic | 1 | Disabled until traffic exists. |
| Scenario | 1 | Compatible contextual safety activity/anchor. |
| InteriorCover | 1 | Reachable permitted interior protective location. |
| Hide | 1 | Available reachable concealment location. |
| InteriorEscape | 1 | Valid reachable exit from current interior. |
| Trapped | .5 | No safe reachable exit; constrained response. |

A chosen CrimeReport objective can combine withdrawal and reporting but the report is delivered only on actual communication commit, not when the action is selected. Normalize positive eligible weights after multiplying by bounded context modifiers; use a saved weighted draw. Initial hide modifier: zero within 5 meters of known threat if an exit exists, one beyond 5 or when no exit exists, still subject to geometry. If no candidate is valid, choose a safe stationary fallback and re-evaluate on navigation or threat change; never select a zero-weight vehicle action.

Human navigation constraints: constrained route checking enabled, avoid perceived threat, climb up to 1.6 meters, drop up to 3 meters, allow stairs/ladders/shallow water/doors, disallow deep water. Treat these as maximums additionally bounded by actual navigation, injury, animation, access, custody and inherited movement capabilities. Unimplemented traversal types are disabled; route checks may not grant climb animations or access keys. Do not create a second navigation mesh for fleeing. Use existing reachable goals, reservations and safe failure handling. A surrender is a distinct persistent state handled by KLASP/Combat/Law; fleeing does not erase injuries, legal history or obligations.

<a id="sec-4-10-10"></a>
#### 4.10.10. Social interaction and escalation

Use a directed encounter state with participant IDs, current stage, intrusion exposure, last meaningful exchange, cooldown, active observation and pending response. Stage is derived from current awareness/irritation/anger and context, not a permanent resident classification. A greeting can be acknowledged without stopping; Antagonize emits a social event, not an attack or guaranteed hostility. The following thresholds and deltas are working DarkProject settings.

| Stage | Entering condition / typical presentation |
|---|---|
| Unaware | No credible awareness; continue existing activity. |
| Aware | Perceived approach, voice or sustained attention; glance/short acknowledgment. |
| Uncomfortable | Irritation ≥ .25; change posture, look toward source, create space. |
| Annoyed | Irritation ≥ .50; warning, refusal, dismissive response or withdrawal. |
| Hostile | Irritation ≥ .75 and directed anger ≥ .45; eligible confrontation, seek help or leave. |
| Immediate danger | Independently perceived serious threat; interrupt any stage and evaluate fear, defense, withdrawal or compliance. |

Initial personal space: intrusion within 1.2 meters for more than two action seconds while the NPC perceives the actor; context suppresses ordinary crowding, authorized treatment, handovers and shared tasks. Increase irritation by `.08 × exposureSeconds × toleranceModifier` while intrusive conduct persists, cap [0,1]. Tolerance modifier is a data-driven range .5–1.5 including seeded variation and informed relationship/context; ordinary friendly proximity may be exempt. A heard respectful greeting reduces irritation by .05 where appropriate; accepted apology .15; antagonize adds .15 irritation and .10 directed anger; repeated unwanted contact within five seconds adds .10; a meaningful obstructive bump adds .10. Physical harm and significant threats use observed events and independent impact policy. One response event per deliberate input/incident, no per-frame spam. Initial speech response cooldown 2 seconds, escalation hysteresis .10 below entry threshold, and recovery after separation under motivation decay. Blocking, injury, busy task and hostile conduct may make greetings unwelcome; do not guarantee relationship gains by repeating inputs. Defuse requires actual perceived action/consent and cannot delete lawful evidence.

Choose tagged authored speech, gesture, gaze, facial expression, body posture and locomotion by intent, observable context, intensity, relationship and voice set. Avoid identical repeated line within the last three lines where alternatives exist; use cooldowns and group timing. Nonverbal fallback remains valid without final voice assets. Provide at least two distinct response presentations per common reaction in Paradiso, with readable text/audio cues for warnings and consent. NPC-initiated conversations use the same event and response system; no forced pause or dialogue menu for ordinary exchanges. Consequential transactions, romance, recruitment and consent use owning service validation.

<a id="sec-4-10-11"></a>
#### 4.10.11. Learning, memory and group influence

Keep short-term encounter observations (initial maximum 32 per resident, with active source/task references protected from eviction) and sparse meaningful memory records with source, confidence, subject, time, importance, valence and outcome refs. Knowledge and observation provenance remain in the shared Knowledge service; Personality stores references and affect summaries, not parallel facts. Durable relationships remain directional and independently owned. Repeated minor interactions aggregate into one bounded summary; store material promises, help, betrayal, witnessed harm and resolved commitments as meaningful references. Do not forget active legal evidence, task obligations or financial records when an emotional memory expires. Short-term unprotected observations expire after 120 equivalent action seconds; meaningful summaries persist until configured reconciliation/retention. Use a initial cap of 64 unprotected summaries, compact older ones into directional history; never evict authoritative source records or active obligations.

Stable temperament references do not change through ordinary experience. Learned offsets modify response tolerance, confidence, withdrawal/confrontation preference and willingness to engage within ±.10 per channel; store provenance and effective limits separately from seeded variation. On a committed significant experience (working importance ≥ .6), apply a data-driven signed change up to .02 once per source event; repeated identical encounter events may not farm adaptation. Daily review moves unreinforced offsets toward zero by .005 per in-game day; repeated material experience may maintain them. Never modify actual relationship trust, qualifications or law via this offset. A major authored character change requires a validated milestone, explicit old/new definition or approved override, reason, effective boundary and migration of compatible runtime state. It cannot grant free skill, rank, membership, money or erase memory. Persist history; loading does not repeat it.

Group decisions use actual known relationships, shared task objectives and authorized communication. Allies may increase willingness/support, share observations with confidence and delay, coordinate following/withdrawal and check on injured members. A group is not a shared brain: each evaluates independent motivations, current state, consent and obligations; fear propagation requires visible behavior or communication, not access to another's private motivation. Repeated forwarded reports preserve lineage and do not multiply evidence. Group leader/mission coordinator uses existing assignment ownership; Union collective action remains voluntary and noncombat by default, Mafia loyalty does not grant legal powers, police coordination follows dispatch. Requests/acceptance, refusal and reassignment remain reason-coded under [§4.7.6](#sec-4-7-6). Do not override protected-character rules or population floors.

<a id="sec-4-10-12"></a>
#### 4.10.12. Schedules, needs and autonomy

Use schedule definitions/packs keyed by district, facility, eligible activity and resident or reusable archetype. Each definition supplies time window, destination/access, task, duration, prerequisites, reservation, fallback and resume policy. Use the facility opening and shift rules in [§6.4.2](#sec-6-4-2) to create actual daily timelines. A resident selects among due obligations, meaningful personal goals, nearby feasible activities and valid interruptions. Needs remain owned by the existing resident life service ([§4.4](#sec-4-4)), not additional duplicative meters. Goal selection can prioritize earning money, acquiring food, resting, socializing, shopping, pursuing a relationship or fulfilling an assignment; actual purchases, wages and consumption use existing authoritative services. Ambitions are persistent data with progress from committed outcomes. No autonomous action can buy without funds, recruit without consent, complete protected story progress, alter faction-operation caps or manufacture inventory.

Activity anchors expose affordances, occupancy, access, alignment and compatible task/animation tags: bench, wall, counter, workstation, bed, social spot, shop display, phone/radio use and waiting/queue point. Reserve by task and release on interruption, expiry, death or streaming handoff; enforce existing building access. NPCs will be able to choose an alternate anchor or activity if occupied. A suspended shift remains the same task/earned segment with elapsed progress; missed time and wage claims follow the agreement. No double task execution or duplicate offscreen resources.

All 500 people retain authoritative schedules. Working-cache ceilings: 200 loaded detailed schedules and 30 loaded packs, with remaining records evaluated through bounded offscreen event queues. Physical schedule presentation starts within 60 meters and stops beyond 90 meters; ambient presentation starts within 75 meters and stops beyond 125 meters. A required task can pin simulation. Outside the active radius, residents continue abstract life; schedule deactivation never deletes a person or halts ordinary offscreen obligations. Persist schedule progress and simulation owner, not cache contents. Vehicle schedules are excluded from Paradiso.

Gambling is an elective scheduled activity with game-specific interests, decision profiles, session budgets and knowledge limits in [§4.21.12](#sec-4-21-12). NPCs use actual funds and seat reservations; no anonymous patrons or hidden cards are exposed to decision logic.

<a id="sec-4-10-13"></a>
#### 4.10.13. Importance, simulation detail and performance

Priority contributions: visible .90, within 15 meters .75, active KLASP interaction focus .50, and observable injury/distress .30. Add applicable contributions and clamp to 2.45. Focus changes scheduling priority only, never motives. Important authored residents and active safety, custody, mission, medical, reporting or dispatch tasks have independent execution priority. Unseen essential tasks cannot starve.

| Simulation mode | Initial cadence / behavior |
|---|---|
| Loaded near/important | Perception 10 Hz under [§4.19.10](#sec-4-19-10), decision 5 Hz with event invalidation, movement/animation on existing action updates. |
| Loaded reduced | Decision 1 Hz, batched perception and simplified presentation; immediate critical event promotion. |
| Offscreen | Event/next-task-boundary evaluation with bounded review (one in-game minute); important actors retain full motivation/decision semantics at relevant events without per-frame graphics or fabricated sight checks. |

Stagger resident updates and cache spatial queries. No all-pairs per-frame scans; no independent clock for each NPC. Offscreen event resolution uses scoped co-location/interaction, travel/work durations, eligible contacts and known observations. Never manufacture a witness solely because a resident is in the same district. Resolve significant danger via the same profiles, action eligibility, resource constraints and recorded outcomes; bounded abstract execution can omit visual variants, not consent, evidence or actual cost. If a situation cannot be resolved equivalently, defer to a supported loaded/authored scenario or explicit safe failure; do not invent a favorable result. Transfer task ownership at a stable revision boundary with pending event/draw IDs, motivation time and reservations; no duplicate execution after stream-in. Sleep uses event-aware chronological resolution and preserves transaction ordering. Simulation budgets cannot weaken mandatory emergency response or story protection.

<a id="sec-4-10-14"></a>
#### 4.10.14. Personality service boundary

Initial game-layer modules: PersonalityCatalog, ResidentPersonalityGenerator, MotivationController, EventResponseResolver, FearResponseController, SocialEncounterController, ResponseSelector, FleeTaskResolver, DescriptorResolver, PersonalityAdaptation, ActivityPlanner and ResidentSimulationPriority. Reuse Astratto/ProjectRPG's audited perception, navigation, animation, task, clock and save infrastructure; names are logical contracts. Personality produces intent, state changes and candidate objectives; KLASP resolves prompts and dispatches, Tasks owns task execution/reservations, Combat executes damage, Law owns evidence/cases, Employment/Factions own agreements/authority and Economy/Inventory own transfers. Knowledge and relationship services own durable observations and directional bonds. Do not create an independent AI service with write access to all authoritative records.

Implement every configuration family, all 19 temperaments and all 18 active channels above under the development requirements in [§3.1.1](#sec-3-1-1). Include a named/unknown descriptor pair, shared and divergent temperaments, authored faction leadership, contrasting shopkeepers, an officer and Regional Tactical comparison, one independent offender, a consenting Union worker, indoor and outdoor escape options, a reportable witnessed incident, blocked exit, repeated social encounter, actual schedule interruption, group interaction, authored personality-change scenario and save/reload/streaming transitions. These use the canonical 500-person island population and commissioned city/sheriff rosters; add no anonymous population or extra formal faction. Use existing locations, props, funds and progression; scenario changes must reconcile with the existing economy and protection gates. Final vehicle/animal-specific profiles, mass voice/animation content and unidentified reference semantics are later research, not missing DevMap or Paradiso human functionality. Acceptance is specified in [§7.2.4](#sec-7-2-4); data/decision inspection must distinguish configured values from actual runtime state. 

<a id="sec-4-10-15"></a>
#### 4.10.15. Personality Engineering Integration

Use scoped observation delivery and deterministic event processing. Required events: StimulusObserved, MotivationChanged, SocialStageChanged, PersonalityIntentSelected, ResponseVariantSelected, ActivityInterrupted, ActivityResumed, RelationshipOutcomeRequested, PersonalityAdapted, AuthoredPersonalityChanged and SimulationOwnerTransferred. Event IDs distinguish a perception delivery, a motivation application, an intent and its committed result; re-delivery does not accumulate the same pulse or grant another relationship change. Store decisions and RNG state at stable boundaries. Publish only authorized projections; diagnostic access to internal values is developer-only. Critical invalidation bypasses routine decision cadence without bypassing validation. Use task revisions and reservation ownership for physical/abstract handoff.

Catalog validation checks all referenced profiles, numerical ranges, ordered curve knots, all 19 distinct temperament tuples and 18 active motivation channels, deterministic weighted selection and future action gates. Expose developer inspectors for observation confidence, effective temperament, motivation decay, fear controller, eligibility/rejection reasons, scores, weighted draws, descriptor confidence, memory/adaptation provenance, schedule owner and priority. Trace replay uses recorded observations rather than private world truth and can force explicit test seeds without changing production RNG. Profile and test as specified in [§7.2.4](#sec-7-2-4). All module names, rates and equations in [§4.10](#sec-4-10) remain working logical contracts subject to source audit.

<a id="sec-4-11"></a>
### 4.11. Population and Presentation



Paradiso supports 500 living people island-wide, including the player. The campaign population is persistent before embodiment; there are no disposable people who acquire a new identity on becoming interesting. A new game creates 499 NPCs and reserves the 500th slot for the player. Living resident and admitted visitor records count whether loaded, offscreen, injured, detained, on leave or in another commissioned county. Dead and departed identities remain historical/off-island records outside the living island count; they cannot participate locally without a validated arrival and free slot. Archives retain accounts, obligations and references and never reuse IDs. The 500 limit is a population admission limit, not permission to delete history or force a departure.

New-game allocation: 44 city police + 15 sheriff personnel + seven Government + 50 Military + 383 civilian/independent NPCs (including ten Mafia members, Union members, medical/custody staff and visitors) + one initially unaffiliated player = 500. These are new-scenario allocation targets, not ongoing faction quotas: local recruitment transfers an existing identity between categories. Military and Government are island institutions and are not multiplied by county. County and district home populations follow [§3.1.1](#sec-3-1-1); later changes occur through documented relocation, employment and housing rather than regeneration or forced mid-save equalization.

Population management evaluates admissions, departures and vacant organizational posts once per world hour. Daily 06:00 civilian arrival processing admits at most four funded eligible people into real free slots; never fill a vacancy by instant nearby combat spawn. Reuse willing qualified island residents for recruitment before declaring external arrivals. Recruitment/generation validates compatibility, consent, post capacity, funded wages/equipment, housing or declared visitor accommodation and arrival access. Scenario requests with no eligible actor defer; significance alone creates no money, gear, rank or person. At full capacity, a new arrival requires a prior voluntary or otherwise authorized departure, not forced retirement, death or deletion. Faction-specific vacancy queues share this capacity service. Military Sunday intake remains its scheduled exception to the four-arrival civilian batch cap, not to the island population limit; qualified local transfers fill vacant posts first, and remaining admissions wait for valid capacity under [§4.7.10](#sec-4-7-10).

Ambient street presentation uses the same population pool. Target 30 discretionary ambient presentations island-wide during 08:00–20:00 and 15 otherwise, hard maximum 50; these are not additional inhabitants and do not cap required mission, police, medical or work actors. At most two optional binds/unbinds per five active action seconds, with commercial/civic/residential/closed density weights 3/2/1/0 and stable largest-remainder zone allocation. The default presentation mix is 18 locals, nine visitors and three residents without fixed housing where eligible schedules support it; no demographic quota overrides resident facts. Each retains the same 19 temperaments, 18 motivations, needs and legal/economic rules. Category never determines criminal propensity.

Bind only at valid actual task/travel positions outside view and interaction range unless continuously represented. Unbinding removes presentation, not location, identity or consequences. No population grants on bind, reload, promotion or re-entry. Pin consequential participants, witnesses, suspects, patients, owners, employees and task participants until their continuity requirements permit abstraction. Advanced narrative eligibility is a tag on the existing resident record ([§4.12](#sec-4-12)), not creation of a replacement person. No faction personnel are generated by ambient presentation. At capacity, safely defer optional arrivals and retain unresolved off-island obligations; preserve all saved records even if a legacy save temporarily exceeds 500. Show counts, reservations, capacity deferrals, roster vacancies and declared funding in development diagnostics.

<a id="sec-4-12"></a>
### 4.12. Adversaries and Recurring Characters

**Subspecifications:** [Purpose, eligibility and state ownership](#sec-4-12-1) · [Character generation, traits and adaptation](#sec-4-12-2) · [Historical events, knowledge and significance](#sec-4-12-3) · [NPC careers and organizational changes](#sec-4-12-4) · [Autonomous objectives and abstract resolution](#sec-4-12-5) · [Defeat, recovery and recurring rivals](#sec-4-12-6) · [Narrative Director, encounter pacing and presentation](#sec-4-12-7)

<a id="sec-4-12-1"></a>
#### 4.12.1. Purpose, eligibility and state ownership

The Adversary System turns significant faction and conflict participants into recognizable recurring characters whose histories produce new opportunities, tensions and consequences. It overhauls world-operation candidate selection, character-event integration, NPC advancement and systemic encounter scheduling within the existing services. It does not create a second registry, personality engine, relationship score, legal simulation or economy. Ordinary residents retain the complete existing social-life simulation. Advanced director eligibility applies to formal faction/Military members and people with a committed significant conflict event: a serious witnessed injury, escape, rescue, betrayal, recruitment conflict or unresolved adversarial grievance of importance at least .6. Routine shopping, poverty, a greeting or unobserved private suspicion alone does not tag an adversary. Consenting personal crew members qualify through their recorded crew agreement. Eligibility can lead to reconciliation, cooperation or friendship as well as hostility.

Persistent identity precedes runtime embodiment. The advanced record references ResidentID, membership/position IDs, personality/modifier refs, relationship/knowledge refs, qualified capabilities, actual equipment, historical outcome refs, appearance/scars, lifecycle/recovery refs, discovery, significance, candidate scenario refs and cooldowns. There is no mutable copy of rank, money, legal guilt or physical inventory. Names and baseline appearances derive from resident origin/individual configuration, not a new faction name reroll when membership changes. A narrative role such as former ally, supervisor or returning rival is an encounter binding, not an exclusive occupational class. Species and supernatural transformation fields from the generic proposal are omitted for Paradiso's human residents.

The Adversary Coordinator indexes eligible actors, submits validated intentions and selects narrative opportunities. Resident/Identity owns people; Personality owns motives/adaptation; Knowledge and Relationships own facts/bonds; Factions/Employment own rank/authority; Tasks owns reservations/travel; Combat/Recovery owns defeat/survival; Missions owns objective sessions; Economy/Inventory owns all payments/items. Each owner validates commands and commits once. Do not implement an all-powerful manager that writes every domain directly.

<a id="sec-4-12-2"></a>
#### 4.12.2. Character generation, traits and adaptation

Four candidate paths are supported: select an existing population resident for a vacant eligible post; elevate the narrative importance of the same resident after an event; bind a suitable existing resident to a scenario; or register an authored identity during validated scenario/arrival initialization. If no candidate exists, defer or request a funded declared arrival within [§4.11](#sec-4-11)'s capacity and cadence. A template cannot conjure a replacement relative, opponent or weapon. Weighted generation resolves prerequisites/exclusions, unique-content limits, compatible body/voice assets and counterplay before commitment. After two failed candidate alternatives, defer with a reason; no infinite retries or rerolls on load. Generation seeds and selected configuration references persist.

Retain the 19 temperaments, 18 motivations and eight combat policies. New traits are grounded references to existing behavior, training, fear, injury, relationship and equipment systems. Each definition has an ID, permitted triggers, prerequisites, exclusions, maximum effect, provenance, presentation, retention and explicit counterplay. Examples include caution after a burn, reluctance to fight alone, learned use of cover, a visible scar, a trained qualification or a preference for a different legally acquired weapon. Training consumes actual time, consent, resources and an eligible instructor/task; equipment acquisition uses a funded transfer. A new tactic changes action selection, not the weapon's damage or the observer's knowledge.

No generic NPC experience level, escalating health/damage, supernatural immunity, regeneration, automatic reinforcement conjuring or reward-quality multiplier is introduced. PowerRating, if used for sorting, is a derived estimate of current equipment, health and qualifications, not a writable stat. Rank and personal fighting ability remain separate. Learning obeys existing ±.10 offsets, maximum .02 change per meaningful root event and daily .005 decay. Repeated minor harm cannot farm adaptations. Major core-personality changes still require an authored milestone and explicit old/new profile mapping. Scars are generated once from actual healed injury categories and compatible appearance assets; they do not create injuries, replace clothing or alter legal identity by themselves. Missing scar content uses an eligible generic grounded variant, never unsupported dismemberment or prosthetic mechanics.

<a id="sec-4-12-3"></a>
#### 4.12.3. Historical events, knowledge and significance

Process committed owner events through the shared event bus: validate ID/revision, deduplicate source lineage, resolve eligible observers and affected relationships, update memory references and bounded learned state, then evaluate future opportunities. Keep priority and reservation changes transactional. A later actor learns an event only through credible observation/report; a relative's secret injury does not give everyone omniscient revenge knowledge. Directed relationship effects obey [§4.5](#sec-4-5)'s one primary delta per root outcome and its existing caps. Reporting the same betrayal through three friends remains one source event.

Use the existing 32 short-term observations and 64 unprotected meaningful summaries per resident, with active tasks, legal evidence, promises and financial obligations protected in their owning services. Maintain up to 32 narrative index entries per eligible actor referencing those records; this index is not a competing history store. Compact low-priority closed narrative references into summaries, keeping source lineage and significant unresolved grievances. Expiring emotional salience cannot erase a warrant, debt, relationship agreement or actual injury.

Narrative significance ranges 0–100. Add 10 for escape from a significant conflict, 15 for surviving a significant defeat, 20 for defeating the player, 25 for a meaningful reconciliation/recruitment, 30 for rescue and 40 for confirmed betrayal; one highest applicable addition per actor/root outcome, then clamp. Only known or directly experienced events drive that actor's emotional response. Significance decays by 2 per world day after seven days without a qualifying event, with a floor of 20 while a material unresolved grievance exists. It prioritizes story candidates and retention only: it cannot increase damage, determine offscreen victory, change legal confidence or override survival. Keep faction approval, affinity, familiarity and significance separate.

<a id="sec-4-12-4"></a>
#### 4.12.4. NPC careers and organizational changes

NPCs use the player's destination-tier duty totals 0/3/6/10/15, approval gates 0/10/25/45/65, qualification/sanction checks and a real authorized vacancy. Replace the NPC authored-mission requirement with one committed equivalent achievement appropriate to the destination tier; a victory over the player is history, not automatic rank. Each achievement names its organization, outcome IDs, evaluator and qualification snapshot. No generic kill-based public-service promotion.

| Destination | Required NPC equivalent milestone |
|---|---|
| Tier 1 | Willing accepted entry, sponsor and training/qualification as required |
| Tier 2 | One independently completed qualified organizational duty evaluated by a valid supervisor |
| Tier 3 | One successful bounded team/representation assignment with actual consenting participants, valid resources and outcome |
| Tier 4 | One completed multi-task coordination or funded operational plan with verified accounts and duty handoffs |
| Tier 5 | Organization-specific authorized succession/appointment/contest, valid institutional continuity and approved incumbent transition under [§4.9.3](#sec-4-9-3) |

For police, evaluate lawful case/public-safety work; Union evaluates representation and funded agreement work, never violence; Mafia evaluates supported family/business/conflict duties; Government evaluates administrative/public-improvement work; Military evaluates qualified service and readiness. Retain organization-specific tier-5 election/appointment rules. A vacancy alone is insufficient; an occupied post may produce an eligible contest opportunity only where that organization's rules allow it. Demotion/suspension requires a recorded authorized finding or supported organizational outcome. Public misconduct, hostility and formal membership are separate: a corrupt officer is not automatically a Mafia recruit.

NPC office changes may occur offscreen within protection/cooldown limits, with player progress rebound to successors. Player promotion still requires all authored milestones; no director event promotes the player, rewrites their accepted affiliations or chooses their response. Institutional authority and lawful ownership survive changes of individual leaders.

<a id="sec-4-12-5"></a>
#### 4.12.5. Autonomous objectives and abstract resolution

At each shared world-hour boundary, evaluate trade, recruitment, local conflict, leadership and control candidates using [§4.9.2](#sec-4-9-2)'s one consequential operation per formal faction or Military service per hour. Scheduled payroll, due Bills, weather and emergency dispatch keep their own event boundaries. Participants require valid location/travel, availability, knowledge, consent or lawful duty, equipment, resources, authority and reservations. Personal crew objectives cannot become an uncapped second faction-operation generator; consequential crew attacks/control activity uses the sponsoring organization's slot, or the independent-operation budget of one island-wide per world hour and the same fatality/control limits.

Visible execution records actual combat/task outcomes. Abstract execution uses the same action eligibility, inventory consumption, travel/work duration, injury rules and protected outcomes. A seeded abstract conflict may compare grounded advantage: P(A succeeds) = clamp(.50 + .20 × (qualified readiness A − B) + .15 × (support A − B) + .10 × (position A − B), .10, .90), with readiness, capped available support/4 and validated cover/route position normalized to [0,1]. Readiness is mean of current health fraction, relevant qualified task proficiency and actual required equipment readiness. Proficiency defaults .5 for a qualified ordinary actor and .75 for an explicitly trained specialist; unqualified tasks are ineligible. This is a bounded task-outcome selector, not a replacement damage or death resolver. The authored conflict definition must provide feasible resource/injury/withdrawal outcomes validated by owning services. Narrative significance never changes P. Store the draw once; if equivalence cannot be established, defer or resolve a safe withdrawal. Viewing/loading the scene cannot reroll or override a committed result.

On stream-in, transfer task execution at one revision boundary with pending outcomes, inventory and reservations intact. Do not resolve the same duel in both modes. Dynamic conflict never silently manufactures evidence: only eligible witnesses and actual acquired reports feed Law. Population floors, one autonomous permanent fatality per day, current mission reservations and service continuity apply before outcome selection.

<a id="sec-4-12-6"></a>
#### 4.12.6. Defeat, recovery and recurring rivals

Combat/Recovery resolves defeat as escaped, restrained/captured, recoverably injured/incapacitated or permanently dead. Survival is resolved at defeat under existing health/downed/medical rules; neither the director nor later player significance can reverse a committed death. A survivor may be absent and presumed dead by the player while the simulation knows they are alive. Persist defeat cause, instigator, injury, actual recovery provider/cost, known observers, legal custody and earliest feasible return time. Injury does not vacate an occupied Military post or clear a sentence.

Only living recovered actors can become return candidates. A pending return references the same ID, actual recovery completion, unresolved history, current schedule and a feasible encounter. Minimum time is the later of medical recovery and 24 world hours after defeat; repeat returns by the same actor require seven world days and a new qualifying history event. No more than one dramatic return is activated island-wide per world day. Captured actors must complete lawful release or an actual recorded escape before returning outside custody. Recovery never grants money, equipment, a promotion or a personality reset. Scars, acquired gear and changed tactics reflect actual intervening events.

A return request is requested → queued → reserved → approaching → active → completed/interrupted/cancelled. Revalidate life, custody, resources and location at every transition. Death cancels pending return; permanent retirement/departure suspends local eligibility until a valid arrival. Historical enemy records may remain inspectable only to the extent known. A failed or interrupted introduction does not force combat, heal the rival or erase a grievance.

<a id="sec-4-12-7"></a>
#### 4.12.7. Narrative Director, encounter pacing and presentation

Use authored scenario templates with dynamically bound eligible people, prior event predicates, relationship/knowledge predicates, destinations, required resources, priority, expiry, cooldown, interruption/failure outcomes and fallback dialogue. Required families are first recognition, rivalry escalation, confrontation, ambush attempt, voluntary recruitment, resignation/betrayal, rescue, reconciliation, recovered rival return, leadership transition and local-control aftermath. Supporting actors are actual willing/authorized residents. Hostility and force require their own motive/authority checks; a template does not grant police guilt or crew obedience.

Evaluate on a qualifying committed event and at world-hour boundaries, never per-frame world scans. Rank eligible candidates by .40 normalized significance + .25 current unresolved-history relevance + .20 feasible location/opportunity + .15 variety, each input [0,1]; use stable scenario/actor IDs for ties. Relevance is 1 for an unresolved directly linked event, .5 for a resolved linked event within seven days, otherwise 0. Opportunity is 1 when all actors can reach the site inside its window, .5 when an optional arrival can still be scheduled, otherwise ineligible. Variety is 1 if neither actor nor scenario family appeared in the last three major encounters, .5 if one did, 0 if both did. No knowledge predicate may consult a private fact on behalf of an uninformed character.

Current pacing intentionally supports frequent memorable encounters while protecting ordinary life: global major-encounter cooldown three normal-equivalent active minutes; same actor cooldown six world hours; same family cooldown three world hours; maximum four major activations per world day, one major encounter active at once, queue maximum 24. Cooldowns all apply, including the stricter return rules above. Ordinary greetings, ambient reactions and nonintrusive history-based lines are not major activations. Queue overflow drops the lowest-priority unreserved request with an explicit cancellation reason; never erase its underlying grievance or task. Expire ordinary requests after 24 world hours if still infeasible; persistent grievances may yield a fresh request after the cooldown without replaying history. These are caps, not quotas or guarantees.

Actors must actually be available and able to reach the encounter. Route from their canonical schedule/travel position; do not teleport a rival to an off-camera corner because the player crossed a trigger. Bind already-loaded actors rather than requiring them to despawn. Offscreen abstraction may advance only completed elapsed travel. A blocked approach defers or cancels; it cannot kidnap a working, incarcerated or mission-reserved actor. Rescues require a nearby eligible ally who knows the danger and can arrive in time. Candidate reservations are bounded, expire after two world hours without feasible progress, and release resources on invalidation. No new attack is generated inside an incompatible mission, custody interaction or protected essential-service access path.

Give rivals distinctive history-based voice lines, visible scars, titles earned through actual events, gestures and brief cinematic framing. Default delivery is an interruptible in-world introduction, maximum six action seconds, with optional player-enabled camera framing and skip/decline where applicable. Accessible subtitles and player camera/input remain available by default. Explicitly accepted authored scenes can use their existing cinematic policy. Combat or danger can interrupt speech; do not freeze other actors, grant invulnerability, force an unwanted duel or defer valid damage until a speech finishes. Cinematic presentation observes committed outcomes and cannot author them retroactively. More dramatic frequency must come from diverse valid opportunities, not manufactured proximity or repeated attacks.

Hierarchy and character intelligence are views within existing Organization, Contacts and journal panels, grouped inside the six phone apps. Display known names/titles, observed scars/traits, public or authorized positions, known relationships, last-known location with timestamp and communicated outcomes. Unknown positions may display an unknown occupant rather than reveal their identity. Private weaknesses, loyalty, objectives, schedules and numerical reciprocal affinity remain hidden until legitimately discovered; no omniscient strategy map. Commands still route through KLASP/authorized physical or established communication context with current permissions.

<a id="sec-4-13"></a>
### 4.13. KLASP: Contextual Interaction

KLASP is the single player-facing interaction layer for the entire world. The player selects an entity, not a menu of abstract verbs. Every available action is derived from the entity's capabilities, the player's state and the current environment. NPCs are not a special input system; they are interactable entities with social, physical, commercial and authority-dependent capabilities. KLASP is a proper system name, not an acronym requiring expansion.

**Subspecifications:** [Activation and targeting](#sec-4-13-1) · [Input modes and action arbitration](#sec-4-13-2) · [Contextual action definitions and prompts](#sec-4-13-3) · [Social intent and NPC response](#sec-4-13-4) · [Execution and physical handover](#sec-4-13-5) · [Interaction service contract](#sec-4-13-6) · [Eligible world-prop manipulation](#sec-4-13-7) · [Presentation Isolation and Container Interfaces](#sec-4-13-8)

<a id="sec-4-13-1"></a>
#### 4.13.1. Activation and targeting

| Activation policy | Behavior |
|---|---|
| Direct | No targeting modifier; present the best nearby, visible, reachable action (take item, open door, use ATM, sit). Press the shown button. |
| Targeted | Hold the normal aim/target input with weapon holstered to acquire a resident or other eligible entity; reveal its contextual actions. Release to disengage. |
| Armed | Holding the same input with a drawn firearm routes to combat aim; valid commands such as threaten or surrender demand may appear, subject to permissions and state. |
| Scripted | An authored mission/service exposes actions through the same resolver with explicit target and priority; cannot bypass domain validation. |

Activation is per action, not per entity. A merchant can be targeted to greet or speak, while a staffed counter can offer a direct Shop prompt; both route to the same commerce service. A body can offer direct Loot and targeted Inspect. Cash, jewelry and drugs use the same direct Take action family. No interaction occurs merely by targeting or walking over an item.

Maintain independent direct candidate, social candidate and locked target references. Query nearby anchors spatially, reject invalid range, occlusion, inaccessible geometry or unavailable entity state, then rank by camera alignment, distance, character facing and authored priority. Use screen-space/camera direction in first person and third person; require actual character reach at execution. Initial score: 45% camera alignment, 25% distance, 15% facing, 10% authored priority, 5% candidate retention. Stable ID breaks ties. Initial configuration: 8 m query radius, 6 m social acquisition, 8 m retention, 1.8 m direct reach, 55-degree half-angle cone, 15 Hz candidate scan, 350 ms occlusion grace. Individual actions may specify stricter range; grace retains the visual target but never authorizes an obstructed action. On holding the modifier, acquire the best eligible social target, retain it until release, invalidation or deliberate target switch. A nearby passerby cannot steal focus. While searching without a valid target, holding aim with holstered weapons does not draw a gun. Switching uses deliberate camera input or remappable cycle controls. No target through walls or unavailable streaming sectors.

<a id="sec-4-13-2"></a>
#### 4.13.2. Input modes and action arbitration

| Mode | Aim/target held | Action behavior |
|---|---|---|
| Free roam | No | Direct prompts; ordinary movement, hotbar and combat controls. |
| Target search | Yes, holstered, no valid target | Search without drawing, firing or inventing actions. |
| Social target | Yes, holstered, valid target | Soft camera focus, positive/negative/special actions; remain world-active. |
| Armed aim | Yes, firearm drawn | Combat reticle and firearm controls; expose only compatible contextual actions. |
| Melee | Explicit Melee Focus or eligible attack/defense/grapple intent; unarmed or active melee weapon | Third-person combat stance, soft opponent targeting and contextual combat actions; no social or firearm dispatch on the same input edge. |
| Session | As defined by action | Modal or world-active service, synchronized handover, minigame or scripted interaction; release modifier alone does not cancel an already committed action. |
| Restricted | Any | Restraint, incapacity, death, mandatory transitions or incompatible cinematic suppress inappropriate prompts and commands. |

Initial bindings: hold RMB / LT for targeting or aiming; F / controller primary contextual button for direct and primary focused action; focused positive and negative use remappable semantic slots (working keyboard F and E, controller X and B); secondary/special uses a distinct remappable slot (working G / Y). LMB / RT during social targeting explicitly requests weapon draw if an eligible weapon is selected; it does not greet, attack or fire on the same press. Require a subsequent fire intent after draw completes. Outside social targeting preserve existing permitted hip-fire/melee behavior. An explicit Melee Focus or eligible melee action enters melee mode under [§4.18.3](#sec-4-18-3); ordinary social focus alone never initiates combat. In melee mode, eligible combat commands take priority even when unarmed. A selected holstered firearm does not draw on an input already owned by melee. R reload, TAB inventory, Q firearm selector and Combat Focus retain their existing meanings. Provide hold/toggle accessibility and conflict checks. Resolve controller glyphs from current bindings rather than hardcoded labels. These are initial game bindings pending inherited-control audit.

Resolve conflicts per physical input: mandatory death/restraint/reaction and safety transitions first; committed action safety/cancel next; active modal/session ownership; eligible combat commands in active firearm or melee mode; focused actions; direct actions; default movement/gameplay. Nonconflicting actions may coexist. Never dispatch two actions from one input edge. An input held across mode changes must be released/rearmed where needed to prevent accidental fire, purchase or transfer. Hold actions show progress and cancel cleanly when eligibility is lost. Ordinary greetings and simple pickups are press actions; consequential or prolonged operations use hold and/or explicit confirmation according to their definition. Confirm purchases, irreversible transfers and agreements in their existing interfaces; do not add unnecessary confirmation to ordinary conversation.

<a id="sec-4-13-3"></a>
#### 4.13.3. Contextual action definitions and prompts

Each Interactable supplies stable entity ID, target anchors, label resolved from known identity, capabilities, interaction bounds, revision and presentation metadata. Action definitions are data-driven: ID, label/localization key, activation policy, semantic input slot, press/hold/confirmation policy, distance and visibility rules, required/blocked state tags, priority, authority predicate, executor service, animation markers, time policy and interruption behavior. Context combines actor, target, accessible inventory, weapon handling, relationships, known identity, task, duty, consent, case grounds, access, service availability and mission state. It cannot disclose private simulation information.

| Entity/context | Direct actions | Targeted / armed actions |
|---|---|---|
| Ordinary resident | Context-specific service or handover only | Greet, Antagonize; subsequent context-sensitive Talk categories, Defuse, Provoke, Warn or Leave/Disengage ([§4.5.3](#sec-4-5-3)). |
| Friend / partner / roommate | Accept prepared handover | Talk, Give Item, Give Cash, Invite or relationship action when mutual eligibility permits. |
| Restaurant clerk | Order (F) | Order, Greet, Tip; armed Hold Up Register under [§4.4.1](#sec-4-4-1). |
| EMT / medical staff | Request Treatment when offered | Greet, Request Treatment; medical service validates eligibility. |
| Merchant / dealer | Staffed counter Shop / Trade | Greet, Talk, Shop, Buy/Sell where available; dealer discovery and trade rules remain [§4.8](#sec-4-8). |
| Employer / faction member | Posted job or workstation | Ask for Work, Discuss Offer, Accept Assignment, Issue Order only with valid authority. |
| Union contact / employer / represented worker | Membership desk or authorized records workstation | Discuss Work, Request Representation, Review Claim, Negotiate Agreement, Coordinate Collective Action as consent and authority permit. |
| Police / government administrator / Mafia contact | Authorized administrative workstation | Discuss Case, Review Budget, Authorize Expense, Talk Business or Ask for Work within known context and permission; never direct private-account access. |
| Officer / suspect / witness | Booking/service station | Question, Request Consent, Detain, Search, Arrest, Surrender or Report as actor/state/grounds permit. Physical misconduct is a separate explicitly modeled action, not authorization. |
| Downed / dead resident | Aid or Loot where reachable | Inspect, Help, carry or permitted search; no social dialogue from dead targets. |
| Loose cash / jewelry / drugs / goods | Take, Inspect, hold for bulk transfer (0.5 action seconds) | Inspect or alternate action when the item definition declares one; no mandatory social targeting. |
| Register / safe / bag / locker | Open, Inspect, Store, Take | Alternative context action if defined; actual contents and access govern availability. |
| Door / bed / wardrobe / ATM / recorder | Open, Rest, Use or Access | Alternate action if defined by object type; no separate object input handler. |
| Eligible manipulable prop / disposal bin | Pick Up; Drop or Dispose while held | Aim held prop and charge Throw; only authored capabilities, valid hands and access ([§4.13.7](#sec-4-13-7)). |
| Custody kitchen / laundry / janitorial station | Start Work | Briefing, eligible work session and result; no supervisor or schedule requirement ([§4.19.4](#sec-4-19-4)). |
| Weapon / evidence / mission prop | Pick Up, Inspect or use | Context-specific action; combat, mission and evidence services validate outcome. |

Only actions eligible in the current context are bound. A known relevant blocked action may show a disabled reason (out of reach, no stock, no consent); never expose secret case or relationship facts to explain absence. Display target name/known descriptor and action/glyph group in lower right; direct actions show a compact prompt, focused targets reveal the larger group. Resolve names and contextual descriptors through the observer-specific rules of [§4.10.4](#sec-4-10-4); internal temperament and private affiliations are not UI labels. Keep mission text separate. Prompt bindings and actual input dispatch use the same resolved action instance containing target ID, action ID and context revision. Never silently redirect a pressed action to a different target. Update UI on resolved changes, not by every NPC independently. Show progress, completion or failure without speculative state changes. Camera blends softly toward the target upper torso/anchor (250 ms acquisition, 200 ms release initial defaults); preserve free movement and partial camera control. Head/upper-body look-at is cosmetic and does not force NPCs to stop. First-person uses the same target rules with restrained camera bias. Combat aim retains its independent muzzle and trajectory validation.

<a id="sec-4-13-4"></a>
#### 4.13.4. Social intent and NPC response

Greet and Antagonize are always ordinary social capabilities for eligible living residents, not faction perks or Combat Focus upgrades. Send an intent event rather than forcing a scripted outcome. NPC response resolves from personality, mood, directional trust/fear/anger/familiarity, current task, observed weapon, informed relationship history, perceived conduct and recent exchanges. A resident may respond while walking, decline, ignore, engage, defuse, leave, report or escalate according to existing AI and Law rules. No automatic hostility from a single input; no universal knowledge of private player state. Track short interaction history and cooldowns; choose tagged authored dialogue/gestures with variation and repetition limits. Persist meaningful relationship/memory changes and actual resulting incidents. Ordinary speech never pauses the world or automatically opens a dialogue menu. Use the shared Personality System ([§4.10.5](#sec-4-10-5)–[§4.10.11](#sec-4-10-11)) for observation, motivation, escalation, response selection and meaningful memory; KLASP focus changes scheduling importance, not private NPC knowledge. Consequential offers use explicit consent and existing agreements. NPC-initiated conversations, cash handovers, work, shopping and offscreen tasks use equivalent intent/execution contracts without requiring a simulated player button or UI.

<a id="sec-4-13-5"></a>
#### 4.13.5. Execution and physical handover

Pipeline: input intent → candidate/target resolution → context snapshot → capability collection → eligibility and priority → resolved prompt binding → input edge/hold → revalidate target, reach, visibility, state, permission and revisions → reserve assets/participants → optional alignment/animation/session → owning service atomic commit → scoped result event → refresh prompts and AI. KLASP never writes money, health, inventory, legal status or relationships directly. Domain services own the mutation; cancellation releases reservations before commit and never rolls back already committed effects by replaying an animation. Every action instance has a unique request ID and a stable target. World pickup, drop, handover and loot use canonical item IDs; visual hand/prop animation represents the same item and never creates a duplicate. Commit at the configured contact marker or immediately for placeholder animations. If interrupted before commit, leave assets with the original source. If interrupted afterward, keep committed ownership/location and clean up visuals. A trade/service session uses [§5.4](#sec-5-4) time policy; social focus and normal physical interactions remain world-active. Target death, movement out of range, streaming, restraint, weapon draw, loss of access or damage interrupts incompatible actions and refreshes prompts.

<a id="sec-4-13-6"></a>
#### 4.13.6. Interaction service contract

Initial game-layer modules: KLASPManager, TargetResolver, InteractionContext, CapabilityProvider, ActionResolver, PromptGroup/PromptManager, InputArbiter, InteractionSession and ActionExecutor adapters. Use Astratto's existing spatial queries, input, cameras, animation, navigation and UI through the shared engine interfaces. Register entities by stable IDs/anchors; no per-NPC input listeners or independent prompt widgets. Scan at bounded frequency, perform visibility checks on top candidates, update camera each frame, invalidate on state events. Unloaded actors use equivalent domain commands and scheduled travel/work time. 

| ID | Resulting behavior |
|---|---|
| K01 | In both camera modes, hold aim with holstered weapon to target a visible NPC; release clears social lock; no accidental draw. |
| K02 | Nearby door, ATM, loose cash, jewelry and drugs show direct prompts and work without holding aim. |
| K03 | Two adjacent NPCs: stable target under movement/brief occlusion, deliberate switch works, obstruction blocks execution. |
| K04 | Explicit draw from social focus transitions to armed aim; no same-press shot; combat aiming and muzzle collision remain valid. |
| K05 | Prompt and input resolve to same target/action; overlapping prompts cannot execute two commands; stale inputs fail without side effects. |
| K06 | Greet/antagonize changes contextual dialogue and reactions without a modal menu, omniscience or forced uniform NPC outcome. |
| K07 | Merchant, faction, police and facility interactions use KLASP with existing authority, consent, range and service constraints. |
| K08 | $100 starter grant is actual currency; take, split, drop, stash and retrieve cash, jewelry and drugs with no duplicate assets. |
| K09 | At $9,900 carried cash, take $500: $100 moves, $400 remains physically at source; bags cannot bypass cap. |
| K10 | Cash or Checking retail purchase, NPC cash payment, ATM deposit/withdraw and pawn sale reconcile lots, reserves, bank liabilities and goods; either lawful retail method works at $999 and $1,000; illicit/informal and title payment constraints hold. |
| K11 | Interrupt pickup/handover before/after commit; source/destination ownership remains correct, no repeated settlement on reload. |
| K12 | Death and formal arrest dispose of carried currency once, including bag cash; stored cash survives; combined recovery does not charge twice. |
| K13 | Theft/loot and evidence preserve provenance; cash/jewelry/drugs cannot duplicate or silently become clean property. |
| K14 | Paused sessions, save/load, streaming and NPC offscreen execution preserve outcomes; transient locks/prompts rebuild, no replay. |
| K15 | Integrated scenario: greet, buy, earn physical cash, stash valuables, collect illicit goods, trade, encounter police and resume life using one KLASP path; remapped and accessible controls pass. |

<a id="sec-4-13-7"></a>
#### 4.13.7. Eligible world-prop manipulation

Authored lightweight props with an explicit `ManipulableProp` capability may be picked up, held, dropped and thrown by players and NPCs. This is not a general ability to pick up arbitrary scene geometry or a substitute for Take, inventory acquisition, weapon pickup, food consumption or evidence handling. A definition contains stable ID, mesh/collider, mass, hand socket and grip, pickup/release animation references, maximum throw speed, ownership/access tags, allowed disposal classes and non-inventory flag. Initial eligible refuse definitions are in [§4.19.4.5](#sec-4-19-4-5). Other props require an explicit definition; decorative packaging created by food consumption remains noninteractive unless separately authored as eligible refuse. The same item/prop instance is used throughout; no ownership transfer on physical pickup.

Direct F / primary contextual button exposes Pick Up within 1.5 m, clear reach/visibility, free compatible hands and permitted state. NPCs submit the same domain command after navigation and reach validation. Reserve target and hand slot, align within 0.35 m of the pickup pose, play a 0.50-second interruptible reach/grab animation (standing/crouched variants), commit at 0.30 seconds by transferring World → Held to the actor's non-firearm hand slot and attaching the canonical mesh to the grip socket. Disable world physics only while held. No bag/grid entry, hotbar binding, sale, ownership change or automatic equip of a weapon. Interruption before contact leaves the prop in world and frees the reservation; after contact preserve the held ID unless the interrupt requires hands cleared. A held prop uses the ordinary hand-item arbitration; cannot draw or equip another hand item until dropped/disposed. Held prop permits movement, camera control and contextual actions but not attacks, consumption or conflicting two-handed actions.

While holding, F offers Dispose at a valid disposal container, otherwise Drop at a reachable location. Drop uses a 0.30-second release animation, commit at 0.20 seconds, restores world physics at a collision-checked hand release point with no deliberate throw impulse. Hold RMB/LT to aim the prop without entering armed aim; hold G/Y (secondary/special) in that mode to charge and release to throw. Charge time clamps at 0.8 seconds; speed = maxSpeed × (0.25 + 0.75 × chargeFraction). Direction follows camera aim with a valid hand-origin trajectory, gravity 9.81 m/s², ordinary collider contact and no homing. Show a subtle aim marker and charge indicator. Release animation lasts 0.40 seconds, commits at 0.18 seconds; use release direction/charge snapshot. Reject an obstructed launch without releasing; cancellation before commit retains held prop. No same-input weapon draw/fire, automatic weapon switch or simultaneous drop. Remapped bindings resolve through InputArbiter. Existing weapon, explosive and held-food controls take precedence for their respective categories.

Track stable prop ID, definition, owner, canonical state (World, ReservedPickup, Held, Airborne, Disposed), pose, velocity, actor/hand ref, reservation/command and release IDs, last valid pose, facility/assignment refs and revision. Held items have one location, not both hand and world. Physics uses ordinary fixed simulation updates; collision callbacks submit candidate disposal events, never award score directly. Restraint, death, forced weapon handling, transfer and invalid hand state release the held prop at a valid nearby world location or return it to the facility's recorded storage/anchor if no safe placement exists; no personal inventory acquisition. Save/load and streaming restore the canonical held/world state; airborne props resume saved position/velocity, and no second release impulse or pickup commit is replayed. NPCs use equivalent reach, grab, carry, drop and dispose actions and interruptible animations. Nonessential offscreen prop tasks can wait until loaded; an abstract completion must use the same unique prop and disposal transaction, not simulated visual collision.

<a id="sec-4-13-8"></a>
#### 4.13.8. Presentation Isolation and Container Interfaces

Typed prompt view data contains action ID, target ID, input binding/glyph, display label, eligibility reason and hold progress; weapon ammunition/status is separate typed HUD data. Glyph resolution is through the input service, not an arbitrary number/string populated by weapon state. Test armed and holstered targeting, switching, empty ammunition, remapped inputs and controller glyphs. Modal inventory/looting, phone and purchase views obtain exclusive UI input ownership; suspend KLASP prompts and direct world actions while the modal is active. Restore the previous eligible context only after close and target revalidation. No duplicated overlays or input bleed; the existing time-domain contract remains unchanged.

Looting has distinct presentations for body (resident portrait and carried/equipped regions), shelf (ordered shelf rows), crate (boxed grid), locker (secured storage and authorization), register (cash lot summary and contents), and generic container (standard grid). All use one authoritative inventory/transaction service, with the real dimensions and accessible contents of the target. Presentation does not alter capacity, ownership, seizure, permissions, grid placement or provenance. Include transfer controls, capacity feedback, accessible navigation and cancellation in each. Bodies cannot expose concealed inventory without the applicable interaction authority. Revalidate when a target is destroyed, moved, claimed or out of range.

Phone use must place the physical device in a natural viewing pose: gaze/head orientation follows the screen within rig constraints; the display is readable from the intended camera, not held against the chest. Use model-specific hand alignment and animation, preserve physical device ownership and interruptions. Validate both cameras, standing/seated supported states, weapon stow and return to normal stance.

<a id="sec-4-14"></a>
### 4.14. Inventory, Equipment and Storage

**Subspecifications:** [Capacity and item representation](#sec-4-14-1) · [Placement, rotation, swapping and transfer](#sec-4-14-2) · [Bags and nested containers](#sec-4-14-3) · [Equipment and action access](#sec-4-14-4) · [Five-item hotbar](#sec-4-14-5) · [Storage, automation and workstation contracts](#sec-4-14-6) · [Inventory transaction outcomes](#sec-4-14-7)

<a id="sec-4-14-1"></a>
#### 4.14.1. Capacity and item representation

The general inventory is a rectangular attaché-style grid. Items have rectangular footprints measured in cells; players can rotate eligible items by 90 degrees to pack them. Capacity is determined by free geometry and stack limits, never weight. The dedicated currency pocket is the explicit value-limited exception ([§4.6.2.1](#sec-4-6-2-1)); ordinary stored currency uses grid footprints. Guns carried in the two-sidearm/two-longarm loadout are outside this grid; their separate hard limit still applies.

Each ItemDefinition provides ID, display name/icon, category, base footprint width/height, rotation permission, maximum stack, usable/equippable actions, compatible equipment slots, physical mesh, and legal/ownership metadata rules. Each ItemInstance or stack record has a stable ID, definition ID, quantity, condition/variant, owner, provenance, canonical location and any lot/attachment/sub-inventory references. Unique guns and bags do not stack. Do not derive inventory state from rendered props.

| Example working footprint | Grid dimensions | Stack behavior |
|---|---|---|
| Cash bundle (ordinary storage) | 1×1 | Value-based lot; working $2,000 per storage footprint; dedicated carried cash pocket uses value capacity instead. |
| Jewelry | 1×1 | Unique piece; compatible wearable slot where applicable. |
| Drug package | 1×1 / 1×1 / 2×1 / 2×2 | Four automatic quantity tiers; one physical object per package, commodity-specific Tier IV cap; preserve cost/provenance lots ([§4.8.2](#sec-4-8-2), [§4.8.7](#sec-4-8-7)). |
| Small consumable | 1×1 | Definition-specific; initial cap 5. |
| Ammunition | 1×1 | Definition/caliber-specific; initial cap 60 rounds. |
| Throwable explosive | 1×2 | Initial cap 2 for identical definition/state. |
| Compact melee weapon | 1×3 | One unique item. |
| Folded garment | 2×2 | One item; no stacking distinct owned garments. |
| Detached backpack / duffel | 3×3 / 4×3 | One container item; contents remain in its own sub-grid. |
| Stored handgun / longarm | 2×2 / 2×5 | One weapon; allowed only in suitable non-carried storage grids. |

These dimensions are starting data, not immutable class rules. A container declares accepted categories and any special restrictions. A gunstore locker accepts firearms; a small shelf may not. There is no separate quantity-based drug capacity layered on top of this grid.

<a id="sec-4-14-2"></a>
#### 4.14.2. Placement, rotation, swapping and transfer

All grid mutations submit commands with source item/container ID and revision, destination container/revision, origin cell, orientation, quantity and unique request ID. Validate rectangular bounds, overlap excluding the moved item, container filters, current access, ownership/custody permissions, quantity, stack compatibility and all carry/equipment restrictions. Preview can show a green/red placement ghost but never mutates state.

Drop commits the entire validated move. Rejection leaves the item in its original location. A swap is one atomic exchange requiring both resulting footprints to fit; do not move one item and strand the other. Multi-inventory transfers revalidate both containers. Quick Transfer uses deterministic placement: compatible partial stacks first, then row-major free placements, testing the default orientation before rotation. If the requested amount cannot fit, show an explicit smaller transfer option; do not silently discard or move a partial amount when the command promised all.

Stack splitting creates a new stack ID and valid placement while reducing the original quantity in the same commit. Stack merging requires identical definition, legal owner, custody status and stack-relevant variant/condition; differing acquisition provenance/cost may coexist only as explicit internal lots. Goods belonging to different legal owners cannot become a single-owner stack. Capacity never exceeds the configured cap. A failed split/merge changes neither stack. Zero-quantity stacks are removed and references updated in the same commit.

World pickup, dropping, looting, trading, confiscation, outfit changes, employee work and death all use these transfer primitives. A world drop creates one authoritative world location and prop projection; if no valid drop placement exists, the operation fails rather than deleting the item. Theft changes holder/location and records provenance without automatically granting lawful ownership.

<a id="sec-4-14-3"></a>
#### 4.14.3. Bags and nested containers

Initial equipment slots: one backpack and one duffel bag. Each wearable bag owns its own persistent grid, initially 5×4 or 6×5 respectively. Equipping a bag moves the bag item to its slot and exposes its contents as a separate carried grid; the contents do not merge into body slots or expand every container. Accessing contents requires the bag to be equipped. A detached bag must be equipped or set down as an accessible world container before its contents can be used.

All bags inside bags are prohibited in Paradiso. A bag can occupy the body grid or a stationary storage grid using its exterior footprint, but never its own descendant container. Check containment ancestry even if the UI hides invalid destinations. Firearms cannot enter any carried bag; otherwise a bag could bypass the hard loadout limit. A bag moving from a stationary location to carried state must validate its entire subtree against carried restrictions before the move.

Unequipping requires a valid body/storage/world destination for the bag's exterior. Contents remain inside; no auto-dump or duplication. A full body grid can still allow a deliberate world placement if valid. When a bag leaves carried/equipped state, hotbar references to its contents become unavailable and update immediately. On death, a carried bag and all contained items are lost exactly once under the recursive disposition ledger, without separately deleting a contained item twice. On arrest, inspect and route its actual contents under the same lawful booking policy; legal contents are preserved in custody, contraband becomes evidence/forfeiture.

Bags have visible attachment meshes and draw/access animations; use finished compatible animations . No weight meter or hidden weight capacity applies. Any future handling penalty must be explicitly designed rather than inferred from grid volume.

<a id="sec-4-14-4"></a>
#### 4.14.4. Equipment and action access

Equip through the context menu command or drag onto a compatible equipment slot. Validate rig, category, slot compatibility, access, combat/custody state and a destination for the displaced item. The swap is atomic. Equipped items have an equipment location; they do not simultaneously occupy grid cells. Empty slots reference nothing. Clothing and bag appearance, weapon sockets, HUD and inventory preview consume this record.

A held manipulable prop uses the same exclusive non-firearm hand slot but is not an owned inventory item; its location and action states follow [§4.13.7](#sec-4-13-7).

Equipment slots include clothing/accessories ([§2.2](#sec-2-2)), backpack, duffel, the four firearm slots, armor and one active non-firearm hand-item slot. Drawing a firearm selects one of the firearm slots without moving it into the general grid. Equipping melee or a throwable from the grid moves/reserves it through the hand-item action contract and requires a valid destination for the previous hand item. Ammunition is consumed from accessible matching carried stacks; storage elsewhere cannot reload a gun.

Armor is an actual item with protection/condition state, not a free bar. Equipped armor counts as equipment rather than grid occupancy. Replacing it returns the previous piece to a valid destination. Clothing or armor changes while in combat are rejected; combat weapon/item actions use their specified draw/use timing. No equip operation changes legal ownership by itself.

<a id="sec-4-14-5"></a>
#### 4.14.5. Five-item hotbar

The hotbar has exactly five slots. Each stores an item/stack reference and supported use action, never a copied item. Only currently accessible carried/equipped usable non-firearm items can be assigned. Firearms use the dedicated selector. A hotbar press submits the normal use/equip command and obeys cooldowns, action priority, resource and custody rules.

For stack consumables the binding follows the surviving stack ID. If a referenced stack is merged into another compatible stack, remap the binding to the surviving ID in the same transaction. Splitting leaves the binding on the original stack unless the player explicitly reassigns it. When depleted, transferred out of carried access, confiscated or lost, clear the binding and show why. Never silently use a remotely stored replacement. Multiple hotbar slots can reference the same stack, but cannot cause duplicate simultaneous use.

<a id="sec-4-14-6"></a>
#### 4.14.6. Storage, automation and workstation contracts

Shelves, containers, wardrobes, lockers and workstations each have a persistent container identity, grid definition, access policy and inventory. An open storage interface shows the player and selected nearby container side by side. Closing it or moving away revokes the interaction session, not ownership. Home storage is not globally accessible; the wardrobe collection remains the specific authorized outfit service defined in [§4.3](#sec-4-3) rather than a universal item-storage exemption.

Employee automation uses assigned source/destination containers and authorized workstations. An assignment defines allowed item filters, target quantities, operating schedule, wage agreement, priority and access. The employee reserves a feasible batch, walks to the source, picks up into its actual carried capacity, travels to the workstation, transfers/operates, and reports completion. A work recipe consumes defined inputs and creates defined outputs through a ledger; packing/restocking can simply move items. No goods appear because an animation played.

When stock, destination space, path, permission, funding or availability fails, enter Waiting/Blocked with a reason and retry policy. Reevaluate instead of spinning every frame. Cancel releases uncollected reservations; already carried items remain with the employee until a valid return/delivery task completes. Death/arrest routes those items through the same ownership and custody rules. Offscreen execution uses equivalent reserved transfer stages and elapsed task duration; streaming cannot execute both a simulated and physical pickup.

<a id="sec-4-14-7"></a>
#### 4.14.7. Inventory transaction outcomes

Emit one InventoryChanged event per committed transaction, containing affected IDs, old/new locations, quantities, revisions and reason. Appearance, HUD, cost basis, quest progress and statistics react to that event idempotently. UI never writes inventory arrays directly. No acceptance path may make an item invisible but still present in a second container. A developer occupancy view and containment-tree inspector are required for diagnosing packing and recursive loss cases.

<a id="sec-4-15"></a>
### 4.15. Phone System

**Design principle:** The smartphone is a functional, persistent personal device and lifestyle purchase, not a generic HUD dressed as a phone. Three manufacturers provide recognizable parodies of contemporary mobile platforms through distinct hardware, navigation, typography, sounds, animations and application layouts. All devices expose the same six functional applications and consume the same authoritative town services. No device grants superior legal authority, hidden information or exclusive progression.

**Subspecifications:** [Device catalog, acquisition and ownership](#sec-4-15-1) · [Exactly six applications](#sec-4-15-2) · [Brand-specific interaction and presentation](#sec-4-15-3) · [Physical device and render-to-texture architecture](#sec-4-15-4) · [Lifecycle, controls and clock policy](#sec-4-15-5) · [Camera and save-contained photographs](#sec-4-15-6) · [Service boundaries and implementation layout](#sec-4-15-7) · [Paradiso behavior contracts](#sec-4-15-8)

<a id="sec-4-15-1"></a>
#### 4.15.1. Device catalog, acquisition and ownership

| Device | Platform identity | Hardware and interface direction | Acquisition |
|---|---|---|---|
| Pane Phone | Tile-oriented platform | Angular colored shell, rectangular display, live tiles, large typography, vertical lists, horizontal panorama transitions, persistent Back/Home controls. | One free starter device issued at character confirmation. |
| Kore ePhone | Compact premium platform | Rounded premium shell, compact icon grid, translucent panels, bottom navigation/home gesture, stacked screen transitions, restrained notification banners. | Purchasable from electronics stock. |
| Aurora Phone | Customizable modular platform | Slim rounded display, customizable wallpaper, home grid and app drawer, expandable notification shade, configurable navigation buttons/gestures and expressive widgets. | Purchasable from electronics stock. |

Use original brand identities, logos, icons, sounds, OS names and UI artwork; fonts and other reusable assets require appropriate project permissions. Use the exact three product names above. No fourth model, app store or downloadable seventh application in Paradiso.

Issue Pane Phone as an explicit one-time creation grant, not a cash purchase or garment/equipment grant. It starts active, empty of photographs, with default preferences and only legitimately introduced contacts. Initial implementation: a dedicated personal phone carry slot holds one canonical device item; spare phones occupy ordinary authorized storage or carried grid locations. The grant does not alter the $100 Pocket Cash or $0 Checking start. New devices have stable instance IDs, owner, holder/location, model definition and local data. A general-store electronics counter is sufficient for Paradiso; it sells finite stock through [§4.6](#sec-4-6) transactions. Initial base prices: replacement Pane Phone $150, Aurora Phone $650, Kore ePhone $1,200; accept Pocket Cash or Checking for lawful retail under [§4.6.2](#sec-4-6-2). Prices are tuning defaults, not approved canon.

Purchasing does not silently discard the previous phone. Activate an accessible owned phone through a safe equipment interaction; validate a destination for the displaced device and commit both moves atomically. Only one phone is active. No remote access to stored phones. Contacts, communications and authorized journal views follow the resident identity when switching; wallpapers, ringtone, layout preferences and photographs remain device-local. No automatic photo cloud synchronization or migration in Paradiso. The player may retain or sell spare devices through normal supported item transactions; require explicit confirmation before erasing device-local data for resale. Ordinary death retains a legitimate active phone under [§4.19.9](#sec-4-19-9); phones inside lost bags follow bag loss rules. Formal arrest secures the phone in personal custody or evidence storage where legally authorized; release returns eligible devices by canonical ID. No access while restrained or incarcerated without a specifically permitted device (none in Paradiso). Critical information remains available through authorized non-phone journal/character views and in-person interactions; losing access to a device cannot permanently block progression.

<a id="sec-4-15-2"></a>
#### 4.15.2. Exactly six applications

| App ID / common name | Required functionality |
|---|---|
| contacts / Contacts | Discovered contacts, names/nicknames, portraits where available, call history, outgoing call, incoming call accept/decline and end call. Service contacts route to actual supported requests; unavailable contacts give a credible outcome. Dialer is a Contacts subview, not an extra app. Contacts includes discovered preferences, contextual relationship labels and accepted social plans ([§4.5](#sec-4-5)). |
| messages / Messages | Persistent message threads, incoming mission/faction/employment/service messages, unread counts, timestamps, at least two authored reply choices in one mission thread and explicit mark-read. No unrestricted text generator or real SMS. Email-style notices use a Messages category, not another app. Social invitations, cancellations and replies use persistent plan IDs and actual schedule/access validation. |
| map / Map | Known locations, discovered services, mission destinations and authorized legal/Heat overlays; pan, zoom, select and set waypoint. No hidden suspects, exact unseen officers or private dealer data. |
| town / Town | A resident-facing portal with Opportunities, Missions, Finances, Character, Legal, Market and permission-filtered Duty/Organization tabs. Reuse existing journal read models; Finances includes wage/tax receipts, balances, net worth, obligations, statistics and savings goals; no remote monetary actions; Character includes optional pinned personal goals; Finances shows itemized lot Bills and Checking opening status; permission-filtered Duty/Organization tabs include authorized budget and labor records, and actionable offers/orders require existing validation and interaction context. Tabs are not separate installed apps. |
| camera / Camera | Live in-world viewfinder, capture, rear/selfie mode, zoom, two original filters (monochrome and warm), review and embedded Gallery with ten persistent photo slots per device. Gallery is a Camera subview, not a seventh app. |
| settings / Settings | Device identity, wallpapers/themes, ringtone, vibration, notification sound, brightness, the model-specific layout options in [§4.15.3](#sec-4-15-3), accessibility, storage usage and explicit photo deletion via Gallery. Changes persist per device; global accessibility overrides remain available outside the phone. |

Each brand may rename displayed app labels or use different iconography, but stable app IDs and functionality remain identical. The home screen, lock screen, notification shade, call overlay, dialer and gallery are shell features or subviews, not additional applications. No real internet, external accounts, OS permissions or monetized app services. Existing [§5.5](#sec-5-5) journal panels remain accessible without a phone when appropriate; no duplicate authoritative data.

<a id="sec-4-15-3"></a>
#### 4.15.3. Brand-specific interaction and presentation

| Feature | Pane Phone | Kore ePhone | Aurora Phone |
|---|---|---|---|
| Home | Six live tiles in a configurable two-column layout; unread tile counters and clock. | Six rounded icons in a 3×2 grid; concise labels and badge counters. | Six icons/widgets on home; app drawer lists the same six apps, not duplicates. |
| App navigation | Lateral panorama and vertical typographic lists; physical-style Back/Home. | Push/pop page transitions, bottom home gesture and back affordance. | Layered sheets, tabs, recents/navigation controls and expandable shade. |
| Calls | Full-width typographic call card with colored action tiles. | Rounded caller card and compact accept/decline controls. | Expandable call banner or full-screen caller card. |
| Camera | Sparse monochrome controls and prominent shutter. | Mode strip, round shutter and thumbnail preview. | Mode carousel, quick toggles and gallery thumbnail. |
| Settings | Accent colors and tile sizes. | Wallpaper, light/dark appearance and ringtone. | Wallpaper, accent palette, home arrangement and navigation style. |

Use distinct original shell animations, startup/lock visuals, selection sounds, ringtones, vibration cues, spacing, typography and physical meshes. Touchscreen-style interaction must have equivalent pointer, keyboard and controller focus navigation. Widgets and live tiles display real committed data, not fabricated messages or balances. All devices have a status bar using the shared in-game clock, network indicator and decorative battery indicator fixed at full charge; battery drain, charging fees, connectivity outages and hardware damage are not required gameplay systems. No real PC clock dependency for phone time. Provide text and icon alternatives for color and motion cues. Using a phone should never pause the simulation or gameplay and phone use can be interrupted by the stated action rules. The player’s character must show an animation bringing it out, using it/staring at it, and putting it away.

<a id="sec-4-15-4"></a>
#### 4.15.4. Physical device and render-to-texture architecture

Use an original engine-native offscreen UI rendering implementation. Astratto must expose or be extended with a game-neutral render-target facility; verify the renderer, texture lifetime, framebuffer state, UI input and camera facilities in the configured runtime. Keep game-specific phone rules in DarkProject. Implement the reusable Astratto facility if it is absent; no separate engine or outside UI dependency is required.

```text
Input context -> PhoneController -> Shell/navigation -> App presenters
                         |                   |              |
                         |                   |        Read models / commands
                         |                   |              |
                         |                   |        Existing game services
                         v                   v
Character animation / pose      Offscreen UI framebuffer
                         |                   |
                         v                   v
World hand-held prop       Screen texture -> presentation mesh
```

- Each device definition supplies a physical mesh, screen UV rectangle, screen material, grip/attachment transform, camera-relative presentation transform, theme and animation/audio profile. The active item is the authoritative identity; its meshes are visual projections, never additional items.
- Draw the shell and current app to one offscreen texture, bind it to an unlit/emissive screen surface, and render a camera-relative phone model in the lower-right presentation layer. In third person, the resident also visibly holds the corresponding model; first person uses a hand/phone presentation consistent with the same action state. If using a separate presentation mesh, both views reference the same texture and device ID. Do not show two conflicting interfaces or use a UI overlay as the sole physical implementation.
- Allocate render targets when needed, validate framebuffer completeness, restore viewport/scissor/depth/blend/render target state after every pass, and release resources on close, model switch, world unload or device loss. Recreate runtime handles on load; never serialize GPU handles. Avoid readback except committed camera captures. Render dirty UI or active transitions at presentation cadence; do not update hidden device textures each frame.
- Initial targets: logical UI 360×640, screen texture 576×1024 (matching aspect ratio), 60 Hz presentation target, open 300 ms, close 250 ms, app transition 150 ms, held-input repeat delay 350 ms and interval 100 ms. Model-specific aspect ratios may use a matching texture/layout; no stretching. These are proposed tuning/performance targets, not measured production values or verified Astratto limits.
- Interpolate camera-relative position, rotation and scale with interface time; synchronize hand/arm poses and finger input animation through the existing action/animation system. In world-active modes use normal collision/action constraints; no phone pose permits weapon firing, clipping or invulnerability. Finished models and animations must distinguish all three devices at release.

<a id="sec-4-15-5"></a>
#### 4.15.5. Lifecycle, controls and clock policy

Physical lifecycle: Hidden -> Opening -> Active -> Closing -> Hidden; interruptions can transition to ForcedClose from any visible state. OS navigation maintains a separate stack (Lock/Home -> App -> Subview), focused element, scroll position and modal confirmation. Calls and notification queues have independent states; an incoming call can exist with the phone hidden. Closing the phone is not equivalent to deleting data or ending a call. Initial call lifecycle: ringing/dialing -> connected -> ended, declined, missed or unavailable; transitions use scheduled events and explicit outcomes.

Initial bindings: remappable PhoneToggle (Up Arrow if free), directional navigation, Confirm, Back, Home, pointer hit testing, and camera capture. Resolve input-context conflicts with inventory, hotbar, aiming and movement. Back pops one view, then Home, then closes the device; Home returns to the shell. Do not pass consumed phone input through to gameplay. Preserve [§5.4](#sec-5-4): ordinary phone browsing does not pause simulation and sentence service. Opening requires a safe committed action boundary, holsters a drawn weapon through normal validation and cannot cancel an already committed hit. Disallow ordinary phone access during combat, active pursuit, restraint, incapacitation, incompatible synchronized actions and custody. Disable Focus through the shared time service when entering phone mode; never stack time overrides.

Live camera and connected calls are explicit world-active submodes: release the phone's modal pause token, use normal gameplay time and permit only their configured controls and locomotion; entering requires valid state, and interruption by combat, capture, damage or incompatible mission action returns to gameplay safely. Call delivery/ringing/timeouts use world time, so do not expire or advance NPC dialogue while paused. Accepting a call from a paused screen queues a validated transition to active gameplay; if interrupted, record a credible end/missed outcome. Incoming messages/calls are delivered by actual world events and persist until read/resolved; UI animation never advances simulation. No offline messages, paid shifts, sentence credit or duplicated calls from reload. Important notifications show a contextual HUD banner and can be revisited without forcing the phone open.

<a id="sec-4-15-6"></a>
#### 4.15.6. Camera and save-contained photographs

The camera must photograph the actual rendered game world, including current residents, equipment, interiors, lighting and environment, using a dedicated collision-validated device camera or existing camera facility. Rear mode uses a plausible phone camera origin; selfie mode faces the resident with appropriate pose. Zoom is bounded field-of-view adjustment, not a teleport or occlusion bypass. Capture excludes HUD, phone shell, viewfinder controls and debugging overlays. Capture resolves a world frame at a valid action boundary; no desktop screenshots, operating-system camera access, PC files or external image APIs.

Each physical phone stores **at most ten committed photographs**, including inactive owned devices. Gallery shows numbered slots/thumbnails, full-image preview, capture time from the world clock, capacity (0/10 to 10/10), and confirmed deletion. If full, disable capture or explain the limit and let the player explicitly delete an image before retrying; never overwrite the oldest image silently. Photograph bytes remain local to that device record inside the game save. A save necessarily resides on the host storage, but there must be no separately exported JPEG/PNG, Pictures-folder entry, screenshot folder, loose cache or cloud upload. Thumbnails are generated in memory from saved images or embedded in the same save container. Do not use machine-specific absolute paths or GPU texture references as photo storage.

Initial encoding: 960×540 landscape or 540×960 portrait, JPEG quality 80 with a 512 KiB maximum compressed payload per image; downscale/re-encode if needed or reject with an explanation. Ten payloads therefore use at most 5 MiB per device, excluding metadata. Store photo ID, device ID, capture event ID, world timestamp, orientation, dimensions, codec, byte length, checksum and compressed image bytes. Camera image processing may use runtime workers if supported, but final commit checks device ownership/access, slot capacity, capture ID and valid action/session revision. A failed or canceled capture consumes no slot. Release temporary buffers. Atomic save checkpoints include photo bytes and metadata together; loading restores actual images, not regenerated approximations of the scene. A corrupt photo is reported and isolated where safe; do not silently reset the album or unrelated save data. A save copied to another compatible installation must retain its photos without external files. No photo-based legal evidence, photo attachments to outgoing messages or cross-device sharing required in Paradiso; these are later extensions subject to knowledge/custody rules.

<a id="sec-4-15-7"></a>
#### 4.15.7. Service boundaries and implementation layout

Logical modules (names illustrative; adapt to Java/native Astratto conventions):

| Module | Responsibility |
|---|---|
| PhoneController / PhoneInputRouter | Validated open/close, input capture, context changes and interruption. |
| PhoneInventoryService | Device instance activation, acquisition, custody and canonical location integration; delegates transfers to Inventory/Economy. |
| PhoneShell / PhoneAppRegistry | Exactly six registered app IDs, navigation stack, app lifecycle, focus, brand-specific presenters. |
| PhoneRenderer / PhonePresentation | Offscreen texture, material binding, model transforms, resource cleanup and character pose requests. |
| CommunicationService | Resident contact references, message threads, calls, notification delivery and read states. |
| PhonePhotoService | Capture reservation, encoding, ten-slot validation, atomic photo records, deletion and decoding. |
| PhonePreferences | Device-local settings and theme data; global accessibility overrides. |

App interface: `onOpen(context)`, `onClose(reason)`, `handleInput(intent)`, `buildView(readModel)`, `onEvent(event)`. UI invokes typed commands rather than writing balances, ranks, cases or inventory. Existing game services publish reason-coded events through the shared event infrastructure; messages and notification IDs deduplicate retries. Call/contact eligibility derives from known relationships, service availability and authored content, not from a global NPC list. No parallel phone economy, mission clock, evidence engine or duplicated relationship data.

```text
PhoneDeviceDefinition(modelId, mesh, screenUV, grip, presentation, theme, appLayout, sounds)
PhoneDevice(instanceId -> ItemInstance, modelId, preferences, photoIds, revision)
ResidentPhoneState(residentId, activeDeviceId?, knownContactIds, threadIds, callHistoryIds)
Message(messageId, threadId, senderRef, recipientRef, body, worldTime, readState, sourceEventId)
Call(callId, participants, state, startTime, outcome, sourceEventId)
Photo(photoId, deviceId, captureEventId, worldTime, orientation, dimensions, codec, length, checksum, bytes)
```

Persist committed state, notification/read flags and event deduplication with the same schema and transaction rules as [§6.2](#sec-6-2)/[§6.3](#sec-6-3). Initial save boundary: manual saves blocked during pending photo capture or active synchronized call action; autosaves defer to completion/cancellation. On load, rebuild the hidden phone shell from the committed active device and preferences, without replaying animations, ringing resolved calls or reissuing starter grants. Persist unresolved scheduled communication events; restore or explicitly terminate transient call sessions under a documented consistent recovery policy (initial default: terminate active calls at safe save boundary with a recorded outcome). Device IDs must resolve to existing items or explicit custody/loss history; active references clear when access is revoked. Legacy saves without phones receive one logged Pane Phone migration grant only if no prior phone/grant exists, preserving money and existing possessions; if slot is unavailable, use named reclaim storage with notice.

<a id="sec-4-15-8"></a>
#### 4.15.8. Paradiso behavior contracts

All three devices and all six apps are required in the completed initial game; finished device art and distinct interfaces are required. Prove one authored outgoing service call, one incoming call, one incoming mission message, one waypoint, read-only finance and authorized legal views, one setting change per brand, and actual ten-photo storage. Provide one electronics purchase scenario and one safe device switch interaction. Integrate with normal character creation, economy, inventory, mission, law, custody, world clock and save paths. No debug-only phone functionality.

| ID | Observable acceptance check |
|---|---|
| P01 | Confirm creates exactly one active Pane Phone and unchanged starting balances; cancel creates none; reload/migration cannot repeat grant. |
| P02 | Purchase Aurora and Kore through finite stock and correct cash/Checking routing; insufficient funds or storage rejects without partial debit; swapping preserves old device identity and local data. |
| P03 | Each device has six functional apps, distinct shell/navigation/camera layouts and hardware; all expose equivalent authorized information with keyboard, controller and pointer. |
| P04 | Live UI renders to physical phone screen in both cameras; opening/closing/interrupting releases input, time and rendering resources with no duplicate equipment or stale textures. |
| P05 | Calls and messages originate from real events; hidden phone notifications, unread counters, accept/decline/missed outcomes, reload deduplication and knowledge restrictions work. |
| P06 | Map, finance, legal and organization views enforce existing knowledge, access and transaction constraints. Phone cannot remotely transfer bank funds or grant authority. |
| P07 | Capture ten different world images; eleventh fails without overwrite; delete one and capture again. Gallery review restores actual image bytes after save/load and copied-save testing, without loose host image files. |
| P08 | Switch devices and verify independent albums/settings, shared resident communications and exactly ten photos maximum per device; inactive device photos remain inaccessible until activated. |
| P09 | Death, bag loss, arrest, evidence custody and discharge preserve canonical device disposition; no phone access in unauthorized custody; no duplicated images/items or recovery grant. |
| P10 | Ordinary browsing freezes world/sentence time; active camera/call uses normal time; attacks, Focus, pursuit, mission transitions and save boundaries cannot exploit time or leave stuck input. |
| P11 | Validate corrupted photo payload, interrupted capture, failed save, render-target recreation and legacy migration without deleting unrelated state or replaying purchases. |

<a id="sec-4-16"></a>
### 4.16. Social Profile

Social Profile measures how the player conducts themselves, particularly exploitation, unnecessary cruelty and corruption. Its named levels are **Professional → Sleazy → Corrupt → Criminal**. Unnecessary killing, finishing downed characters and indiscriminate rampages push the profile toward Criminal and can affect story opportunities, relationship reactions and eventual endings.

Do not conflate this with a criminal record, employment, faction membership or universal reputation. A Mafia member can act professionally, while a corrupt officer may have no public convictions. The Criminal label describes a conduct tier, not proof of a particular legal offense. An unwitnessed action can change Social Profile without revealing the act to every NPC. NPC reactions must be grounded in their own knowledge, relationships or credible public reputation; story conditions may independently use the internal profile.

**Conduct score:** Initialize at 0, clamp to 0–100 and derive Professional 0–24, Sleazy 25–49, Corrupt 50–74, Criminal 75–100. Confirmed unnecessary harm +10, attack on a helpless resident +20, unnecessary killing +30, abuse of official authority +15, deliberate theft +5. For one act apply only the highest matching delta. Proportionate defense and lawful necessary force add zero; uncertain classifications add zero until resolved. Once per world day with at least one completed legitimate duty and no negative conduct event, subtract 2 (minimum 0). Persist reason-coded events; no paid reset. Show tier and history in Character view. Include an opportunity requiring score ≤24 and an informed relationship reaction to a known misconduct event. Final endings remain outside Paradiso.

<a id="sec-4-17"></a>
### 4.17. Weapons and Loadout

**Subspecifications:** [Weapon Ownership, Categories and Loadout](#sec-4-17-1) · [Gunstore Modification and Appearance](#sec-4-17-2)

<a id="sec-4-17-1"></a>
#### 4.17.1. Weapon Ownership, Categories and Loadout

Three top-level categories exist: **Guns, Melee and Explosives**. Guns have a physical carry family, Sidearm or Longarm, and a handling class. These are distinct fields so a display category cannot bypass capacity.

| Gun class | Default carry family | Design distinction |
|---|---|---|
| Pistols | Sidearm | Magazine-fed general-purpose handguns. |
| Revolvers | Sidearm | Cylinder-fed handguns with distinct reload behavior. |
| SMGs | Longarm | Compact automatic weapons; not an extra concealed pistol slot. |
| Shotguns | Longarm | Multiple-pellet or defined single-projectile ammunition; spread and reload variants. |
| Assault Rifles | Longarm | General-purpose selectable/automatic rifle handling. |
| Small Rifles | Longarm | Lightweight carbines with lower carry/handling burden in animation and statistics, not reduced grid or slot rules. |
| Tactical Rifles | Longarm | Precision-oriented semi-automatic or burst rifles. |
| Sniper Rifles | Longarm | High-precision long-range weapons with dedicated aiming optics. |
| Machine Guns | Longarm | Sustained-fire weapons with higher recoil and slower handling. |

Class distinctions above are canonical content families; individual data assets specify exact behavior. Paradiso requires all 27 canonical firearm models across nine classes, plus the complete canonical melee and explosive catalog. Each firearm has a distinct finished mesh, sound identity, model-specific reload and validated handling behavior. Stand-ins are not accepted .

The hard limit remains **two concealed sidearms and two longarms, four firearms total**. Every carried firearm consumes one matching weapon slot regardless of whether drawn, holstered or visually contained by carried gear. Firearms cannot enter the general carried grid or bag grids to evade this rule. Stationary storage can contain additional firearms with configured footprints. Melee weapons, explosives, ammunition and supplies use the grid. An active melee item is represented in an equipment slot; its inventory location changes atomically when equipped ([§4.14](#sec-4-14)). No infinite weapon wheel.

Longarms attach visibly to configured sockets while carried; stowed sidearms remain concealed. Concealment affects observations, not actual inventory state. A visible holstered longarm can cause concern; drawing or threatening with it creates stronger contextual reactions. Merely carrying a visible weapon is criminal only where an explicit law says so. NPCs use the same carry limits and visibility contract.

Owned, carried, stored and equipped are independent concepts. Ownership never makes a stored gun immediately accessible. A picked-up gun retains provenance and may remain stolen/unowned. A swap when full must explicitly choose a legal destination for the displaced gun; otherwise reject the transfer. Death recovery returns eligible owned guns to their registered Storage/Gunstore Locker, never directly to an equipped slot.

<a id="sec-4-17-1-1"></a>
##### 4.17.1.1. Canonical firearm manufacturers and model progression

The canonical firearm catalog contains **27 distinct models: three progressively better models in each of the nine handling classes**, comprising six sidearms and 21 longarms. Model progression is an internal balancing classification, not a player-facing rarity or level system. Each successive model must offer better overall base gameplay performance within its class while retaining its class identity. Individual statistics need not all increase. The three internal tiers are Standard (I), Professional (II) and Elite (III).

| Manufacturer | Origin | Identity |
|---|---|---|
| Hawthorne Arms | American | Traditional civilian and military firearms manufacturer. |
| Kessler Defense | European | Police, military and tactical firearms manufacturer. |
| Shinrai Industries | Japanese | Modern, precision-engineered firearms manufacturer. |

Manufacturer identity is independent of progression tier; no company is restricted to a single tier. The canonical model names use short military designations, commercial model numbers and distinctive product names. Display the model name alone in the HUD and firearm selector; show the manufacturer in gunstore and inspection interfaces and appropriate weapon branding.

**Sidearms (6 models)**

| Class | Tier I — Standard | Tier II — Professional | Tier III — Elite |
|---|---|---|---|
| Pistols | M19 (Hawthorne) — $550 | KX-17 (Kessler) — $1,300 | Ronin 45 (Shinrai) — $3,100 |
| Revolvers | Model 36 (Hawthorne) — $600 | Marshal .44 (Hawthorne) — $1,438 | Regent .50 (Kessler) — $3,000 |

**Longarms (21 models)**

| Class | Tier I — Standard | Tier II — Professional | Tier III — Elite |
|---|---|---|---|
| SMGs | M11 (Hawthorne) — $825 | KP-9 (Kessler) — $1,550 | Viper 45 (Shinrai) — $3,350 |
| Shotguns | Model 580 (Hawthorne) — $700 | KSG-12 (Kessler) — $1,625 | Raijin 12 (Shinrai) — $3,825 |
| Assault Rifles | M14A (Hawthorne) — $1,250 | KR-56 (Kessler) — $2,075 | Ronin 762 (Shinrai) — $3,700 |
| Small Rifles | C17 (Hawthorne) — $900 | KC-36 (Kessler) — $1,888 | Tora 556 (Shinrai) — $2,550 |
| Tactical Rifles | MR-21 (Hawthorne) — $900 | Adler 762 (Kessler) — $1,888 | TRX-308 (Shinrai) — $2,550 |
| Sniper Rifles | Model 710 (Hawthorne) — $950 | Falken 338 (Kessler) — $2,150 | SRX-50 (Shinrai) — $3,975 |
| Machine Guns | M82 (Hawthorne) — $10,000 | KM-46 (Kessler) — $12,625 | Raijin MG (Shinrai) — $15,250 |

Parenthetical manufacturer abbreviations are table annotations, not part of the model names. Manufacturer totals are Hawthorne Arms (10), Kessler Defense (9) and Shinrai Industries (8). The catalog names and manufacturer assignments are approved canon; external name/trademark clearance has not been performed.

Each model is a separate base definition with stable identity, manufacturer, handling class, carry family and internal progression tier. Base performance is governed by the audited weapon statistics and combat contracts ([§4.18](#sec-4-18)). The table specifies canonical base purchase prices in game dollars, before any additional charges or modifications. Small Rifles and Tactical Rifles share the submitted Tactical / Other Rifles price ladder. The approximate Machine Gun figures are adopted as exact catalog prices. Numeric performance statistics remain undecided. Lawful retail accepts Pocket Cash or Checking under [§4.6.2](#sec-4-6-2); illicit or informal sales are cash only; prices are data-driven and may be revised through explicit balance changes. Model numbers are names, not binding ammunition specifications.

Model progression is separate from the individual-instance modifications in [§4.17.2](#sec-4-17-2). Purchasing upgrades or attachments never changes a weapon's base model or tier. Do not use rarity colors, stars or visible tier numbers to represent progression. Communicate relative quality through model identity, appearance, performance and pricing.

All 27 canonical firearms are mandatory for completed Paradiso; the nine-class slice may be used only as an internal integration milestone. Each model requires a complete tested animation, sound, grip, equipment and inventory configuration.

<a id="sec-4-17-1-2"></a>
##### 4.17.1.2. Canonical melee and explosive catalog

The following eight combat options are approved canon, in addition to the 27 firearm models in [§4.17.1.1](#sec-4-17-1-1).

| Category | Canonical display name | Gameplay classification |
|---|---|---|
| Melee | Unarmed | Fists; default combat state, not an inventory item. |
| Melee | Baton | Blunt melee weapon. |
| Melee | Pool Cue | Blunt melee weapon. |
| Melee | Baseball Bat | Blunt melee weapon. |
| Melee | Knife | Bladed melee weapon. |
| Melee | Axe | Bladed melee weapon. |
| Explosives | Grenade | Throwable explosive; base purchase price $12,000. |
| Explosives | Sticky Bomb | Adhesive explosive; base purchase price $16,000. |

Unarmed combat uses the existing melee combat contract ([§4.18.3](#sec-4-18-3)) without occupying a carry slot or grid cell. The five physical melee weapons and two explosives follow the existing inventory and equipment rules ([§4.14](#sec-4-14)). The three-tier firearm progression and manufacturer assignments do not apply to these options. Explosive prices are per item; the submitted $15,500 middle price is reserved without an assigned item because only two explosive models are canonical. Physical melee prices, numerical statistics, footprints and detailed explosive behavior remain subject to design and balancing. The existing Paradiso minimum of at least one physical melee weapon and one throwable explosive is unchanged; the full catalog is canonical content rather than an expanded initial game asset-count requirement.

<a id="sec-4-17-2"></a>
#### 4.17.2. Gunstore Modification and Appearance

Each gun is an individual instance referencing a base definition, condition/state, installed attachments, upgrade levels and finish. Modifying one never changes every gun of that model. A dedicated gunstore GUI shows the owned accessible gun, compatible slots, installed parts, effects, stock, total price, required account and preview. Available attachment slots include optic, muzzle/suppressor, laser and supported class-specific slots. Incompatible attachments cannot be selected; a slot can hold only its allowed attachment set.

Scopes, suppressors and lasers are attached meshes with configured sockets and observable function. Optics alter aiming presentation/magnification; suppressors change sound/perception signatures without making shots undetectable; lasers have visibility rules and an aim indicator that cannot reveal targets through walls. Upgrades modify bounded statistics through data assets. No additive upgrade can violate the weapon's supported fire modes, ammo type or attachment constraints.

Repaint, recolor and camouflage use a separate tab within the dedicated GUI. Preview is temporary and free. Confirm validates ownership/access, compatible rig/model, part/service stock, funds and capacity for replaced parts. Debit, consume/install parts and apply finish atomically. Replaced owned parts enter the player's grid or an explicitly chosen store locker; reject if no valid destination exists. Store-supplied service materials are consumed from declared stock. Cancel changes nothing. Save every installed part and finish on the gun instance and render it consistently in both cameras, inventory preview and NPC hands.

Initial scope: at least one functional optic, suppressor and laser across compatible guns; one paid statistical upgrade; two colors and one camouflage. Every class must declare its compatibility table even where a specific attachment is unsupported. Lawful retail accepts Pocket Cash or Checking under the payment-purpose rules ([§4.6.2](#sec-4-6-2)).

<a id="sec-4-18"></a>
### 4.18. Combat and Movement

The combat system combines responsive third-person gunplay, animation-driven melee, contextual cover, physical damage reactions and adaptive NPC behavior. First-person gunplay uses the same authoritative combat rules; unarmed and equipped-melee-weapon combat executes exclusively in third person. The selected feel is **grounded action**: gunfire is dangerous, armor and cover matter, stamina and injuries influence decisions, and treatment has value without becoming constant maintenance.

All mechanics operate through modular, interconnected components. Input responsiveness and believable physical weight are joint requirements. Do not make animation playback a second source of ammunition, damage or authority. Every combat definition contains concrete values and transitions at scenario validation. Begin with [§6.4.2](#sec-6-4-2) defaults where a specific existing weapon/action definition does not supply a value; tune with versioned repeated combat scenarios.

**Subspecifications:** [Combat Controller and action arbitration](#sec-4-18-1) · [Gunplay](#sec-4-18-2) · [Melee combat](#sec-4-18-3) · [Animation and locomotion](#sec-4-18-4) · [Damage, armor, injury and reactions](#sec-4-18-5) · [Cover system](#sec-4-18-6) · [Weapon and throwable actions](#sec-4-18-7) · [NPC combat AI](#sec-4-18-8) · [Materials and environmental interaction](#sec-4-18-9) · [Combat Focus](#sec-4-18-10) · [Camera, feedback and accessibility](#sec-4-18-11) · [Logical architecture](#sec-4-18-12) · [Execution pipeline](#sec-4-18-13)

<a id="sec-4-18-1"></a>
#### 4.18.1. Combat Controller and action arbitration

The CombatController coordinates combat execution, AI requests, validation and state transitions. KLASP owns shared player target/aim intent arbitration and dispatches validated combat requests; CombatController remains authoritative for firing, damage and weapon states. Use concurrent state domains for locomotion, weapon handling and combat actions rather than one enormous mutually exclusive enumeration.

| State domain | Required states/examples |
|---|---|
| Locomotion | Idle, walk, run, sprint, crouch, strafe, cover traverse, falling. |
| Weapon handling | Holstered, drawing, ready, aiming, firing, reloading, swapping, empty. |
| Combat action | Neutral, melee, grappling, defending, dodging, countering, staggered, incapacitated, dead. |
| Restrictions | Restrained, interacting, synchronized action, mission control, custody limitations. |

Each ActionDefinition supplies eligibility, resource costs, windup/active/recovery timing, cancellable windows, compatible states, priority, synchronization markers and cleanup. Initial input buffer: 150 milliseconds for discrete actions, with per-action override. A buffered command is revalidated on execution; it is not a promise to fire after death or consume an item no longer owned. Held fire is sampled as held intent, not an unlimited queue of shots.

Priority order: death/incapacitation and mandatory restraint transitions; valid severe reactions; committed synchronized-action safety; defensive/cancel actions in permitted windows; normal attacks/weapon actions; cosmetic transitions. Movement may coexist with aiming/firing where supported. A light flinch need not cancel a shot; a configured stagger can. Restrained, incapacitated and dead actors cannot attack or equip freely. On interruption, release target/resource reservations and resolve any already-committed consumption exactly once.

<a id="sec-4-18-2"></a>
#### 4.18.2. Gunplay

Provide third-person over-the-shoulder aim, shoulder switching, hip fire and configurable aim assistance. First-person aim reads the same aim intent with an appropriate camera/weapon presentation. Camera targeting finds the intended point; the weapon muzzle then performs its own collision/trajectory query to that point. A wall between muzzle and target blocks the shot even when the camera sees around it. Near-obstruction posture lowers/offsets the weapon visually without granting wall penetration.

WeaponDefinition fields include damage, fire mode/rate, projectile or hitscan mode, spread, recoil impulse/recovery, effective range, ammunition type/capacity, reload stages, draw/holster duration, aiming speed, penetration budget, sound signature and compatible parts. Default ordinary bullets may use hitscan for Paradiso; visible tracers are feedback, not a second damage projectile. Explosives use simulated projectile/fuse behavior. Every weapon must explicitly declare its mode.

Accuracy combines movement, stance, sustained-fire bloom, handling and injury effects within configured bounds. Recoil combines camera displacement, weapon motion, upper-body animation and damped recovery; camera correction cannot alter an already resolved shot. Aim assistance can slow or modestly guide aim within visibility/range rules but cannot acquire occluded unknown targets or override muzzle collision.

Fire execution validates the equipped instance, action state, trigger mode, rate gate and loaded ammunition. Commit ammo decrement and shot ID before resolving collision/damage. Failed firing consumes no ammunition. Seed spread from saved action state for reproducible tests; do not reroll a queued shot by changing camera. Automatic firing obeys simulation timing and cannot gain fire rate from higher frame rate.

Reload uses authoritative staged markers scheduled on the action timeline: magazine/cylinder/shell transitions determine when ammunition actually moves. Visual animation events confirm synchronization but do not independently grant ammo. Interrupted reload preserves the last committed ammunition stage. Tactical reload, empty reload and per-shell reload are definition-driven. Reserve ammo comes from actual compatible carried stacks. Infinite NPC ammo is not permitted.

<a id="sec-4-18-3"></a>
#### 4.18.3. Melee combat

**Scope and combat intentions.**

**Eligibility:** Melee combat applies when the character is unarmed (no active weapon drawn) or has an equipped melee weapon active in hand. Carrying a holstered firearm does not prevent unarmed melee. Drawn firearms and active explosives use their own weapon modes; switching to melee requires a valid holster or equipment transition. Ordinary held props remain governed by KLASP unless explicitly defined as melee weapons.

Melee combat is a contextual, third-person, animation-driven physical combat system combining targeted locomotion, directional attacks, defensive timing, stamina management, grappling, wrestling, ground combat, environmental interactions and procedural physical reactions. The system uses four fundamental combat intentions: Melee Focus, Attack, Defense and Grapple. Each intention represents a requested action rather than a predetermined animation. The combat controller dynamically determines the appropriate action based on relative positioning, distance, movement velocity, directional intent, character physique, fighting style, combat proficiency, stamina, injuries, balance, environmental clearance, opponent state and previous actions. Combat must produce fluid, responsive, cinematic and physically convincing confrontations without relying on rigid attack sequences, excessive animation locking or simplistic proximity-based damage calculations. Melee Focus is ordinary target acquisition, available without progression or meter consumption; it is not the unlockable slow-time Combat Focus ability ([§4.18.10](#sec-4-18-10)). Attack has regular (light) and heavy variants; Defense has sustained guard and directional/timed evasion variants. Grapple requests entry or a compatible transition; movement and existing action intentions govern follow-ups and escape. Exact physical bindings require a conflict-checked input audit.

Combat takes place exclusively in third person, with the camera positioned to provide clear visibility of the controlled character, opponents, physical interactions and surrounding environment. Entering combat transitions the camera into an appropriate combat-oriented perspective while preserving continuous movement and camera control. Camera positioning dynamically accommodates character height, opponent positioning, environmental obstructions, multiple participants and synchronized interactions. Grappling, wrestling, takedowns and environmental actions may introduce subtle contextual camera adjustments without interrupting player control or transitioning into detached cinematic sequences. Camera behavior must remain smooth, readable and responsive, avoiding excessive shaking, abrupt repositioning or obstructed visibility. Entering melee from first person automatically blends to third person before execution; camera switching to first person is unavailable while melee remains active. On safe exit, release the combat camera and restore the prior eligible view preference. No change of camera cancels a committed action or changes its outcome.

Establishing Melee Focus creates a soft target lock on an eligible opponent and transitions the character into a combat-ready stance. Movement becomes relative to the opponent, allowing forward advancement, backward retreat, lateral strafing, circular footwork and defensive repositioning while maintaining appropriate body orientation. Target selection considers camera direction, proximity, hostility, existing engagement and immediate threats. Characters may switch targets, disengage or return to ordinary locomotion. Target assistance must not forcibly rotate characters beyond plausible movement limits or pull them through obstacles. NPCs use the same targeting and combat locomotion architecture as the player.

**Contextual attacks and animation profiles.**

Regular attacks and heavy attacks are contextual action categories rather than fixed animations. Available animations include straight punches, hooks, uppercuts, body punches, kicks, close-range strikes, running attacks, directional attacks and fighting-style-specific variations. The selected action depends on the distance and orientation of the opponent, current movement, previous attack, available space, fighting proficiency and physical state of both participants. Repeated attacks form fluid combinations through compatible animation transitions rather than requiring predetermined sequences. Directional movement modifies the available action pool. Attacking while running selects an appropriate moving attack, while attacking from outside valid reach initiates a bounded approach or results in a miss. Repeated animation selection is discouraged through weighted variation and recent-action history.

Male and Female characters share identical fundamental combat mechanics but possess distinct default fighting animation repertoires. The Male repertoire emphasizes forceful punches, committed body movement, wrestling, lifting, tackles, slams and powerful grappling animations. The Female repertoire emphasizes agility, kickboxing, rapid combinations, controlled footwork, evasive movement, mixed martial arts-inspired actions and dynamic takedowns. Both repertoires contain unique animations and shared fundamental actions. These are default presentation profiles rather than biological restrictions. Individual fighting style, strength, fitness, experience, physique and training determine actual combat capabilities. Neither sex is inherently assigned superior damage, stamina, defense or grappling effectiveness. Male and Female characters can acquire and utilize compatible animations from any supported fighting style.

Every human NPC and the player possesses an independent combat profile defining their fighting style, skill levels, physical conditioning, combat experience, learned techniques, tactical preferences, defensive tendencies and behavioral characteristics. NPCs must not share a universal fighting capability or identical animation repertoire. Individual residents should be recognizable through the way they stand, move, attack, defend, grapple, recover and respond to pressure. Two residents with identical height, weight and physical conditioning may fight substantially differently because of differences in experience, personality, confidence and training.

**Fighting disciplines, proficiency and progression.**

Supported fighting types include Untrained Civilian, Street Brawler, Boxer, Kickboxer, Muay Thai Fighter, Karate Practitioner, Taekwondo Practitioner, Wrestler, Judo Practitioner, Brazilian Jiu-Jitsu Practitioner, Mixed Martial Artist, Police Defensive Tactics Specialist and Military Close Combat Specialist. Fighting types are extensible data-driven profiles rather than rigid character classes. Each fighting type defines preferred stances, movement patterns, attack families, defensive animations, grapple preferences, combination structures, tactical tendencies, recovery behavior and compatible techniques. Residents may possess proficiency in multiple fighting types simultaneously and combine compatible techniques during combat.

Untrained civilians primarily use basic punches, improvised strikes, inconsistent defensive movements, awkward footwork and instinctive grappling. Their movements may appear hesitant, exaggerated or poorly coordinated. Street brawlers favor aggressive pressure, committed punches, improvised combinations, tackles and irregular fighting rhythms. Boxers emphasize controlled footwork, compact defensive stances, punching combinations, evasive upper-body movement and timed counterattacks. Kickboxers combine punching and kicking animations with coordinated movement and distance management. Muay Thai fighters possess distinctive close-range and clinch-oriented animation repertoires. Karate and Taekwondo practitioners emphasize their respective striking styles, movement patterns and characteristic techniques. Wrestlers prioritize grappling, positional control, takedowns and transitions between standing and grounded engagements. Judo practitioners emphasize balance-dependent throwing and grappling animations. Brazilian Jiu-Jitsu practitioners prioritize grounded positional interactions, defensive escapes and controlled grappling transitions. Mixed martial artists combine compatible striking, defensive and grappling techniques according to context. Police defensive tactics specialists emphasize controlled restraint, defensive positioning and lawful apprehension. Military close combat specialists emphasize disciplined movement, committed actions and efficient transitions appropriate to their training.

Combat proficiency is measured independently for each resident and each supported fighting discipline. Proficiency is categorized into seven initial levels: Untrained, Novice, Beginner, Intermediate, Advanced, Expert and Master. These levels represent progressive familiarity, consistency, coordination, reaction quality, technique availability and tactical decision-making. The underlying proficiency values are continuous, allowing meaningful differences between residents within the same displayed skill category.

Untrained residents possess limited technique availability, inconsistent timing, inefficient movement and unreliable defensive behavior. Novice residents understand basic actions but frequently exhibit poor coordination under pressure. Beginner residents demonstrate recognizable fundamentals and limited combinations. Intermediate residents perform established techniques consistently and respond more effectively to changing combat circumstances. Advanced residents utilize broader repertoires, controlled transitions, improved defensive behavior and greater tactical awareness. Expert residents demonstrate sophisticated movement, reliable execution, efficient stamina usage and extensive contextual action availability. Master-level residents exhibit exceptional consistency, adaptability, movement quality and proficiency within their trained discipline. High proficiency does not grant immunity to injury, exhaustion, physical limitations or unfavorable circumstances.

Combat skill is further divided into independent competency attributes, including striking proficiency, kicking proficiency, grappling proficiency, wrestling proficiency, ground combat proficiency, defensive proficiency, counterattack proficiency, footwork, reaction speed, tactical awareness, balance control, technique consistency, composure and weapon-specific melee proficiency. These attributes develop independently. A resident may be an excellent boxer but possess limited wrestling experience, while another may be highly proficient in grappling but lack refined striking ability. Overall combat proficiency is derived from relevant competencies rather than represented exclusively by a single universal fighting statistic.

NPC combat profiles are generated through correlated distributions influenced by personal background, age, training history, occupation, recreational activities, lifestyle and accumulated experience. Important authored residents may possess explicitly configured fighting styles and skill levels. Ordinary residents receive persistent seeded combat profiles during initialization. Most residents should possess limited or moderate combat experience, while highly trained fighters remain comparatively uncommon. Professional athletes, experienced combat sports participants and appropriately trained service personnel are more likely to possess developed proficiencies, but occupation alone does not guarantee expertise. Joining a faction, receiving a promotion or equipping a uniform must not automatically grant advanced fighting capabilities.

NPCs and the player improve their combat skills through relevant training, participation in combat sports, practice, qualified instruction and accumulated gameplay experience. Progression is gradual and discipline-specific. Participating in boxing activities improves relevant boxing competencies rather than automatically increasing proficiency in unrelated grappling disciplines. Combat experience may improve familiarity with physical confrontation, composure and applicable skills without instantly teaching specialized techniques. Existing gyms, recreational facilities, wrestling venues, cage fighting arenas and organizational training programs provide legitimate opportunities for skill development. NPCs may independently attend training activities according to their schedules, interests, finances, ambitions and available facilities.

Fighting proficiency influences animation selection, movement quality, technique availability, reaction timing and execution consistency. The same attack intention may produce an awkward, uncoordinated animation for an untrained civilian and a more refined, controlled animation for an experienced fighter. Advanced techniques become available only when the resident possesses the necessary proficiency, physical capability and compatible fighting profile. However, ordinary physical actions remain accessible to untrained residents. Skill progression expands and improves the resident's animation repertoire rather than merely increasing numerical damage.

**Individual behavior and defense.**

Combat personality is evaluated independently from combat proficiency. Residents possess behavioral tendencies such as aggression, caution, confidence, impulsiveness, composure, persistence, intimidation susceptibility, pain tolerance, willingness to escalate and willingness to disengage. A highly trained resident may avoid unnecessary fights, while an untrained but aggressive resident may frequently initiate confrontations. Fear, anger, embarrassment, loyalty, desperation, intoxication where supported, existing injuries and perceived danger may alter a resident's immediate behavior. Personality determines whether and why a character fights; combat proficiency determines how competently they perform available actions. These behavioral values reference the existing Personality System ([§4.10](#sec-4-10)); the combat profile owns learned capabilities and tactical preferences, not duplicate emotion or motivation records.

Individual fighting behavior must exhibit persistent tactical variation. Some residents favor aggressive advancement, others prefer defensive movement, maintaining distance, counterattacking, grappling or cautious disengagement. Residents may favor particular techniques, develop habitual combinations and demonstrate recognizable fighting preferences. These preferences are weighted rather than absolute, allowing NPCs to adapt when their preferred actions become unavailable or ineffective. NPCs should not execute identical responses merely because they share the same fighting type or proficiency level.

Defensive combat distinguishes between sustained guarding, active evasion and timed counterattacks. Sustained defense establishes a protective stance, with the character responding to incoming attacks through contextually appropriate blocking animations. Active defense produces evasive responses selected according to movement direction, opponent position, incoming attack context and defensive proficiency. Defensive animations include backward evasion, lateral movement, upper-body avoidance, guarded movement and contextual retreats. Successfully timing an evasive action against an incoming attack creates a temporary counterattack opportunity. Performing an offensive action during this opportunity selects a compatible counterattack animation and transitions directly from defense into offense. Blocking, dodging and countering are governed by animation phases, physical positioning, stamina and proficiency rather than unconditional invulnerability. A qualifying timed block may also open a configured counter window; ordinary sustained guarding alone does not guarantee one. Counter opportunities record target and expiry; no unconditional invulnerability.

Defensive effectiveness varies between individuals. Untrained residents may react prematurely, hesitate, fail to maintain their guard or become disorganized under sustained pressure. Experienced fighters display more controlled movement, consistent defensive timing and contextually appropriate reactions. Characters cannot indefinitely maintain an impenetrable guard. Exhaustion, injury, compromised balance, overwhelming pressure and deteriorating composure reduce defensive effectiveness. Defensive behavior must remain readable through physical animation rather than relying exclusively on hidden statistical calculations.

**Grappling, wrestling and ground combat.**

Grappling is a persistent two-character interaction state rather than a single attack animation. Initiating a grapple attempts to establish physical control over an eligible opponent within reach. Successful engagement creates a synchronized interaction between both participants, allowing contextual follow-up actions while maintaining physical contact. Grapple entry considers relative orientation, movement, opponent resistance, environmental clearance, balance, physical capability, fighting proficiency and available contact points. Front, rear, side, standing, moving and grounded grapple states provide different compatible action families. Characters can transition between holds, reposition during an engagement, resist control, disengage or initiate contextual wrestling actions.

Regular offensive intentions during grappling produce appropriate grapple follow-ups. Heavy offensive intentions may transition the opponent into a more vulnerable interaction state or initiate a compatible heavy grapple action. Directional movement modifies available wrestling actions and the intended direction of displacement. The wrestling repertoire includes standing holds, clinches, throws, takedowns, trips, tackles, lifts, body slams, suplex-style animations, sweeps, reversals, grounded transitions and contextual releases. Actions are selected according to the current grapple state, fighting proficiency and physical compatibility rather than requiring an independent control for every wrestling move. Each action has authored eligibility requirements, physical compatibility constraints, interruption rules and recovery transitions. Characters cannot perform physically incompatible lifting or displacement animations solely because an action was requested.

Grappling remains interactive for both participants. The controlling character does not gain unconditional authority over the opponent's movement. The opposing participant may resist, escape, reverse, recover or interrupt an engagement when permitted by their physical state, proficiency and available actions. Relative strength, balance, stamina, injury, technique and experience influence the interaction without guaranteeing an outcome based exclusively on body weight or height. A trained wrestler may execute more controlled grappling interactions than an inexperienced but physically larger resident. Grapple control terminates when the interaction becomes physically invalid, either participant becomes incapacitated, environmental obstruction prevents continuation or an eligible external interruption occurs.

Ground combat becomes available when a participant falls, is knocked down or is brought into a grounded interaction through wrestling. Grounded characters retain dedicated defensive, recovery and escape states. Standing and grounded participants have distinct contextual animation pools, while two grounded participants may enter synchronized wrestling interactions where supported. Ground combat proficiency influences available transitions, positional control, defensive behavior and recovery quality. Characters must transition naturally between standing, kneeling, seated, prone, supine and recovery poses. Getting up depends on orientation, surrounding space, injury, balance, exhaustion and interruption state. Grounded characters must not instantly snap back into a standing animation or become indefinitely trapped in an unavoidable attack loop.

**Action phases, contact and physical adaptation.**

Every offensive action is divided into anticipation, commitment, active contact, follow-through and recovery phases. Animation definitions specify action-buffering windows, interruption permissions, valid transitions, movement allowances, contact markers and recovery requirements. Intentions received during an existing action may be buffered for the next compatible transition. Early anticipation phases may permit cancellation into movement or defense, while committed actions impose appropriate recovery requirements. Heavy attacks generally have greater commitment and longer recovery than regular attacks. Successful combinations transition through compatible poses without returning unnecessarily to an idle stance between every action.

Melee damage is resolved through physical contact rather than proximity alone. During designated active contact windows, swept collision volumes associated with animated body segments or equipped melee weapons are evaluated against the opponent's current body collision volumes. Collision volumes follow the final adapted skeletal pose. An attack that does not establish valid contact cannot inflict damage. Contact resolution considers blocking state, defensive movement, existing armor, attack properties, injury state and the authoritative damage system. Each attack instance records its resolved contacts to prevent unintended repeated damage from overlapping collision volumes. Visual impact, sound, physical reaction and damage must correspond to the same resolved event. Use the shared DamageController ([§4.18.5](#sec-4-18-5)); an explicitly authored multi-contact action may resolve distinct contact markers once each, never duplicate the same contact.

All combat animations use a universal humanoid rig that supports independently variable height, weight, limb length, skeletal frame, muscularity and body composition. Animations are authored against a canonical reference skeleton and retargeted to the individual performing them. Joint rotations, normalized animation phases, semantic contact markers and relative movement intentions are preserved while absolute bone positions are reconstructed from the character's actual dimensions. Inverse kinematics, motion warping, stride warping, pelvis adjustment, joint constraints and procedural pose correction maintain believable positioning across different physiques. Short, tall, skinny, heavy, stocky and muscular characters must be capable of using the same underlying animation library without requiring separately authored versions of every action.

Character physique influences physical reach, stance width, movement characteristics, inertia, collision dimensions and interaction compatibility. Taller characters naturally possess different reach envelopes and eye positions from shorter characters. Heavier characters exhibit different momentum and displacement characteristics from lighter characters. Muscularity, actual strength and conditioning remain distinct attributes. Physical appearance must not directly determine combat proficiency. Combat animations adapt to these differences while preserving the character's recognizable physique throughout movement, grappling and physical reactions.

Paired combat animations operate within a shared interaction coordinate frame. Each participant retains an independent skeleton, animation controller, collision representation and authoritative physical state. Shared semantic anchors define required contact relationships between participants. The interaction solver calculates compatible root positions, orientations and skeletal adjustments based on the actual dimensions of both characters. Contact anchors are maintained throughout synchronized movement using bounded procedural corrections. Extreme differences in height, width or limb proportions may require alternative animation variants. The system must reject physically incompatible interactions rather than stretch limbs, distort geometry, teleport participants or allow severe body intersection.

Physical reactions use a hybrid of authored animation and procedural physics. Characters remain under animation control during ordinary combat, while physical impulses and joint-level adjustments produce variable reactions to resolved contact. Reaction selection considers contact direction, relative momentum, body mass, stance, balance, injury and existing movement. Available reactions include flinching, recoiling, stumbling, stepping backward, losing balance, bracing against surroundings, falling and collapsing. Partial ragdoll blending allows individual body regions to react physically while the remainder of the character maintains an authored pose. Full ragdoll is reserved for appropriate falling, incapacitation and uncontrolled physical states. Recovery transitions must reconstruct a valid animation pose from the character's actual physical orientation.

**Balance, stamina, injury and environment.**

Balance is a continuous combat variable representing the character's ability to maintain stable movement and posture. Rapid directional changes, committed attacks, collisions, exhaustion, grappling, injuries and external physical reactions may temporarily compromise balance. A character with compromised balance may require additional recovery movement before resuming unrestricted combat. The physical animation controller may generate corrective steps, altered foot placement, upper-body adjustments and stumble animations. Body mass influences inertia and physical displacement, while fitness, stance and proficiency influence stability and recovery. Larger characters are not automatically immune to physical reactions.

Stamina is consumed by attacks, heavy attacks, defensive movement, grappling, wrestling, sprinting and other physically demanding combat actions. Exertion costs vary according to the selected action, character conditioning, technique efficiency and current physical state. Low stamina reduces sustained combat effectiveness, movement quality, recovery speed and the availability of demanding contextual actions. Complete exhaustion significantly reduces attack effectiveness until sufficient recovery occurs. Characters recover stamina during reduced exertion, defensive repositioning and disengagement. Exhaustion is reflected through breathing, posture, slower recovery, less composed movement and appropriate animation variations. Experienced fighters may execute familiar techniques more efficiently, but proficiency never eliminates physical exertion.

Injuries influence combat movement, animation selection and physical capabilities. Existing injury records determine applicable movement restrictions, discomfort reactions, impaired balance, reduced endurance and recovery limitations. The animation system incorporates injury-specific pose corrections and compatible action variants without requiring a separate combat controller. Injured characters may become more cautious, abandon previously preferred techniques, attempt to disengage or surrender. Injuries persist after the encounter according to the existing medical and recovery systems.

Environmental awareness influences action eligibility and physical presentation. The combat controller evaluates nearby walls, furniture, obstacles, elevation changes, doors, confined spaces and other characters before selecting actions requiring substantial movement or displacement. Compact animations are preferred in restricted environments, while open areas permit greater movement variety. Contextual environmental interactions may use eligible surfaces and objects when supported by authored animation definitions and valid physical clearance. Characters can collide with surroundings, stumble against obstacles or brace themselves during appropriate reactions. No cinematic interaction may bypass collision, property access rules or environmental constraints.

**NPC intelligence and encounter escalation.**

Multiple-opponent combat uses individual targeting, spatial awareness and engagement coordination. NPCs evaluate available space, allies, opponent positions, relative threats and their own emotional and physical state before choosing actions. They may reposition, defend, attack, retreat, assist another participant, hesitate, disengage or surrender. Engagement coordination reduces overlapping animation attempts and prevents several characters from occupying the same physical space without requiring opponents to stand motionless and wait for an artificial turn. External participants may interrupt existing combat interactions when physically and mechanically valid. Paired actions must release their reservations and contact constraints safely when interrupted.

NPC combat intelligence uses contextual action evaluation rather than predetermined attack loops. Every eligible action receives a dynamic suitability score derived from the resident's fighting profile, current intentions, proficiency, opponent state, physical condition, environmental circumstances and recent action history. Invalid actions are excluded before selection. Remaining actions are evaluated using weighted preferences, controlled variation and individual behavioral tendencies. Higher-skilled NPCs evaluate situations more consistently and exhibit better tactical adaptability, while lower-skilled NPCs demonstrate greater uncertainty, hesitation and execution inconsistency. Difficulty emerges from individual resident capabilities and circumstances rather than universal increases to NPC damage, health or reaction speed.

NPC decision-making operates exclusively on information available through their perception and combat awareness. Residents cannot read the player's unexecuted intentions, automatically identify hidden state values or respond perfectly to every upcoming animation. Reaction delays, attention, visibility, environmental distractions, experience and composure determine response quality. Skilled opponents remain challenging through credible decision-making, proficiency and physical execution rather than artificial input-reading or immunity to ordinary combat rules.

NPCs adapt during ongoing confrontations based on observed outcomes. Repeatedly unsuccessful actions may become less desirable, while successful actions may gain temporary preference. Residents may recognize changes in opponent behavior, become more cautious following injury, increase aggression when confident or reconsider participation when exhausted. Experienced fighters adapt more consistently than inexperienced fighters. Adaptation must remain bounded by the resident's actual knowledge, available techniques and perception. An NPC cannot instantly acquire a new fighting discipline or become artificially more powerful simply because an encounter is progressing poorly.

Combat does not necessarily continue until death or incapacitation. NPCs evaluate their circumstances continuously and may change their intentions during an encounter. Participants may surrender, retreat, cease aggression, become intimidated, accept de-escalation or seek assistance. Confidence, injuries, fear, exhaustion, relationships, motivation, numerical disadvantage and perceived danger influence these decisions. An experienced fighter may voluntarily disengage from an unnecessary confrontation, while a reckless or desperate resident may continue despite deteriorating circumstances.

Melee encounters support contextual social escalation through Provoke, Defuse, Warn and Disengage actions. Hostile encounters may begin with verbal confrontation, threatening posture, guarded movement and changes in interpersonal distance before physical combat occurs. These actions interact with the existing contextual interaction and personality systems. Initiating a confrontation does not automatically guarantee that the opposing resident will fight. Witnesses respond according to their perception, relationships, personality and applicable legal circumstances. Combat events generate persistent consequences through the existing injury, crime, reputation, relationship and memory systems. Provoke uses the existing hostile social intent family, Defuse uses the existing de-escalation action, Warn is a contextual verbal warning (not legal authority), and Disengage uses the existing Leave/withdrawal intent. KLASP owns social dispatch and Personality owns responses.

**Weapons, animation architecture and persistence.**

Equipped melee weapons use the same fundamental combat controller, targeting, locomotion, action arbitration, collision resolution, stamina and physical reaction architecture as unarmed combat. Weapon-specific animation repertoires and contact volumes replace incompatible unarmed actions while preserving compatible movement and defensive transitions. Individual residents possess independent proficiency with supported melee weapon categories. General unarmed combat experience does not automatically confer expert weapon proficiency. Equipment changes must respect current combat commitment and interruption rules. Weapons are represented by actual inventory and equipment instances rather than temporary cosmetic objects created by animations.

The animation architecture consists of a shared fundamental combat library, Male and Female default animation repertoires, discipline-specific animation modules, proficiency-dependent execution variants, contextual paired animations, defensive transitions, physical reactions and procedural adaptation layers. Compatible animations may be shared across multiple fighting profiles to minimize unnecessary asset duplication. New fighting types are introduced through data definitions and animation modules without modifying fundamental combat logic. Every animation contains metadata describing compatible rigs, fighting styles, required competencies, supported physical states, contextual requirements, transition rules, contact phases and procedural adjustment limits.

The complete execution pipeline consists of intention interpretation, target resolution, combat-state evaluation, fighting-profile evaluation, contextual action filtering, proficiency validation, weighted animation selection, physical feasibility validation, interaction reservation where required, skeletal retargeting, motion warping, inverse kinematics, animation execution, swept contact detection, authoritative outcome resolution, physical reaction generation and transition into subsequent combat or recovery states. Gameplay outcomes remain authoritative and independent of rendering quality. Reduced simulation detail may simplify presentation but must not fabricate successful contact, bypass combat restrictions or alter resolved outcomes.

Every resident's combat profile, learned disciplines, individual competency values, training history, accumulated experience and persistent fighting preferences are saved as part of their canonical identity. Streaming, unloading, loading, changing clothing, gaining or losing weight, changing employment, joining factions or receiving promotions must not regenerate or arbitrarily replace these attributes. NPCs may continue developing their skills through valid offscreen training and simulated activities. Derived animation availability and temporary combat states are reconstructed from authoritative records when required. Residents remain subject to the same combat rules regardless of narrative importance, occupation, faction membership or whether they are controlled by the player or artificial intelligence.

The same exclusively third-person melee combat architecture supports ordinary street fights, self-defense, police restraints, sanctioned cage fighting, boxing, wrestling competitions and other eligible close-quarters encounters. Activity-specific rules determine permitted actions, victory conditions, damage limits, surrender behavior and legal consequences without introducing independent combat engines. The system must remain data-driven and expandable, allowing additional attacks, defensive actions, fighting profiles, wrestling interactions, skill competencies, reaction animations and environmental actions to be introduced without modifying fundamental combat logic. Cage fighting and wrestling retain their explicit competition contracts in [§4.22.9](#sec-4-22-9) and [§4.22.10](#sec-4-22-10). Boxing and discipline practice are supported through shared training/activity definitions; standalone scored boxing rules and exact training schedules are not specified here.

All animation counts, selection weights, proficiency thresholds, training progression rates, stamina costs, timing windows, motion-warping limits, collision tolerances, resistance calculations, reaction thresholds and damage coefficients must be established through controlled gameplay testing and versioned configuration. The described fighting types, seven proficiency levels and individual competency attributes constitute binding DarkProject feature requirements with provisional numerical tuning rather than independently measured combat parameters. Final numerical balancing must be validated against physical plausibility, responsive third-person gameplay, NPC behavioral diversity, animation compatibility and simulation performance.

<a id="sec-4-18-4"></a>
#### 4.18.4. Animation and locomotion

Use audited multidirectional blending as the baseline, with motion matching permitted where compatible with the shared animation controller to support idle, walking, running, sprinting, crouching, strafing and combat stance transitions. Implement the baseline at the configured runtime if it is not already available; a verified motion-matching implementation can replace the baseline only if it meets the same tests. Acceleration, deceleration and facing retain physical weight without excessive input delay.

Layer lower-body locomotion independently from upper-body aim, fire, reload and handling. Additive layers provide recoil, breathing, flinch and directional reactions. IK maintains hand grips, weapon alignment, feet and contact with cover/props. Root motion and bounded warping control contextual melee and interactions; ordinary movement remains collision-authoritative. Animation events synchronize sound, equipment visuals and interaction contact to already scheduled gameplay markers.

Physical animation blends the skeleton with procedural impulses while retaining controllable joints where appropriate. Draw, holster and swap attach the same gun instance to the configured hand/holster/sling socket at a validated marker. If interrupted before the marker, preserve the prior authoritative equipment state; after it, preserve the new state. Cameras and previews consume the resulting state consistently.

<a id="sec-4-18-5"></a>
#### 4.18.5. Damage, armor, injury and reactions

Characters maintain independent health, armor, stamina, balance and localized injury states. A DamageEvent includes event/attack/source/target IDs, magnitude, impact position/direction, hit region, damage type, reaction strength and relevant material/penetration result. Normalize resources to 0–100 as a starting representation; weapon and attack values are tunable.

Resolution order: validate contact and target state; evaluate region/material/armor; calculate health, armor, stamina/balance changes; assign injury; determine incapacitation/death; choose reaction; publish feedback. Armor protection depends on coverage and condition. An uncovered region is not protected merely because the global armor bar is nonzero. Armor degradation belongs to the actual equipped item. Avoid negative resources and duplicate damage from multiple listeners.

Injuries have region, severity, source and treatment state. Initial effects: leg injury reduces sprint/dodge capability; arm injury worsens aim/reload handling; torso injury slows stamina recovery; severe head impact increases stagger/incapacitation risk. Clamp combined effects so the resident can still reach help unless explicitly incapacitated. No mandatory complex surgery, permanent limb loss or hidden wound-maintenance loop is required.

Health does not fully regenerate simply by hiding. Basic supplies restore a configured amount or stabilize; medical treatment consumes stock and treats eligible injuries. Stamina and balance recover through valid rest states. Repeated untreated injury creates meaningful disadvantage; routine food and sleep do not erase serious injury. Downed state uses one configured recovery window and valid aid actions; finishing a downed person applies real damage and Social Profile/observed legal consequences.

Hit reactions consider direction, strength, region, velocity, current animation, balance and environment. Possible outcomes: flinch, stagger, stumble, interrupted action, fall, incapacitation or death. Blend animation and ragdoll according to control state. Getting up requires a valid pose/space query; blocked recovery seeks a safe local placement without teleporting through barriers. A ragdoll is the same resident entity, not a replacement corpse plus living duplicate.

<a id="sec-4-18-6"></a>
#### 4.18.6. Cover system

Detect nearby cover through collision queries and geometry analysis, with authored tags on at least one standing and one crouched cover scenario. A valid cover record identifies surface, height, outward normal, usable extent and current transform/revision. Support standing/crouched cover, traversal, leaning, blind fire and contextual aiming. Entry validates reach, collision and free stance space before positional alignment/IK.

Cover is a movement/action state, not damage immunity. Muzzle and hit queries still use actual geometry. Leaning and aiming expose parts of the body; blind fire uses reduced accuracy and valid muzzle clearance. Seamless exit returns to ordinary locomotion; sprint/dodge can request allowed exits. If cover is destroyed, moved or loses usable geometry, invalidate it immediately and release the actor into a collision-safe stance. Never retain a reference to deleted cover or force the character inside a moved object.

<a id="sec-4-18-7"></a>
#### 4.18.7. Weapon and throwable actions

InventoryController validates ownership/location and slot capacity; WeaponController handles the equipped gun's operation. Combat never creates a weapon because a selector entry exists. Draw/holster/swap use contextual animations and cancellation windows. Stored equipment requires an actual transfer before selection.

Melee items use durability only if their definition enables it; no separate mandatory repair grind. Explosive use validates an accessible item, safe throw origin and active state, reserves one unit during preparation and consumes it when released/committed. Cancellation before commitment returns the reservation; cancellation after release cannot restore the item. A dropped live explosive remains a world projectile with the same fuse and ID. Blast damage applies distance/material obstruction and the common damage pipeline once per target; self-damage and collateral evidence use the same rules.

<a id="sec-4-18-8"></a>
#### 4.18.8. NPC combat AI

Combine perception, behavioral state machines and utility-based selection. NPCs evaluate sight, sound, last-known threats, health/injuries, ammunition, confidence, nearby allies, available cover and assignment constraints. Behaviors include engage, defend, reposition, search, flank where feasible, retreat, surrender and seek cover. Personality, aggression, confidence and proficiency create variation without separate physics rules. The Personality System ([§4.10](#sec-4-10)) supplies shared temperament, bravery, combat policy, fear response and withdrawal/defense objectives; Combat owns execution and resources. No second morale or fear simulation.

Awareness contains last observed position/time and source. Nearby allies share reports through configured communication range/channel and delay. Losing sight does not preserve exact player position. Suppressors change audibility and interpretation rather than making shots universally silent. Decision updates can be staggered for performance, but actions remain promptly interruptible by critical damage/state changes.

NPCs use the same combat, ammunition, inventory, damage and animation systems as the player. No impossible reloads or permission-free arrests. Police tactics respect valid grounds and surrender; a surrendered or restrained resident changes threat evaluation. Criminal NPCs can choose misconduct, which generates the same observed incidents. Retreat requires a reachable goal; surrender is a persistent interaction state, not a brief animation before automatic firing resumes.

<a id="sec-4-18-9"></a>
#### 4.18.9. Materials and environmental interaction

Surface definitions supply collision response, impact effects, resistance, penetration cost, ricochet permission where implemented, destruction threshold and sound. Penetration resolves through ordered entry/exit surfaces against a finite projectile budget; an absent penetration definition means blocking, not shooting through everything. Damage to destructible props changes authoritative geometry and invalidates cover as needed.

Impacts produce contextual particles, decals, debris, audio and physical impulses. Budget cosmetic debris independently from gameplay collision so particle limits do not erase cover. Nearby walls/furniture constrain attacks and interactions. Paradiso requires representative hard, soft and breakable surfaces, one movable prop and one destructible cover object. Full building destruction is not required.

<a id="sec-4-18-10"></a>
#### 4.18.10. Combat Focus

Combat Focus is a required-to-implement, player-elective ability unlocked through progression, distinct from ordinary melee target focus ([§4.18.3](#sec-4-18-3)) and KLASP social targeting, which is always available and consumes no meter. **Initial unlock:** complete an early in-world combat training opportunity available to any unaffiliated or affiliated resident. It is not exclusive to a faction. Upgrades require defined milestones/purchases and improve meter capacity, efficiency or contextual targeting feedback; ordinary combat remains viable without it.

Initial maximum 100 units; consume 20 units per unscaled active ability second while held/toggled on, applying a world/action time scale of 0.35. Input/camera aiming remain responsive. Standard weapon cadence, NPC actions, physics and projectiles share the slowed simulation; the player gains aiming time, not unrestricted normal-speed firing. Disable Combat Focus during sanctioned activities that prohibit it and while restrained, incapacitated, in custody, in modal interactions or an incompatible synchronized action. Depletion, invalid state or player cancellation ends it and restores time through the shared service.

Initial regeneration: begin after 10 active seconds without attacking or taking damage; restore 5 units per normal active second, capped at the unlocked maximum. Pause, sleep, offline time and repeated menu opening grant none. Death preserves the post-event meter rather than refilling it for free. Upgrade effects are bounded data modifiers; faction reputation or conduct can unlock opportunities but does not create a second hidden Focus resource.

Feedback can highlight visible threats and contextual aim points; it cannot identify people through walls, expose hidden evidence or grant guaranteed hits. Slow time, firearm selector and cinematics use a single precedence/resume policy so scales never multiply accidentally or remain stuck after exit.

<a id="sec-4-18-11"></a>
#### 4.18.11. Camera, feedback and accessibility

Camera offsets and interpolation adapt to movement, aim, shoulder, cover, melee and contextual actions. Active melee enforces third person under [§4.18.3](#sec-4-18-3); first-person feedback applies only to eligible non-melee states. Collision avoidance must not push the view through solid geometry or grant an aim origin outside the character. Separate camera motion from authoritative targeting where possible; deterministic aim validation uses the actual valid camera/muzzle transforms.

Feedback combines recoil, animation, directional audio, vibration, effects and impact response. Intensity scales with weapon characteristics, hit magnitude and state; it must remain readable during multiple simultaneous events. Offer reduced shake, toggleable vibration, aim assistance, subtitles for crucial calls, and visual equivalents for essential audio cues. First-person feedback uses the same event IDs and cannot produce duplicate damage or resource consumption.

<a id="sec-4-18-11-1"></a>
##### 4.18.11.1. Mandatory asset-level animation, audio and destruction quality

All 27 firearms require a unique model-bound reload asset set, including the applicable empty/partial reload variants, interruption and completion states, hand contacts, visible magazine/cylinder/ammunition presentation appropriate to the fictional model, and animation event IDs connected to the existing authoritative ammo transaction. Do not substitute an identical generic animation across models. Verify each model in both cameras, moving/stationary and interrupted by damage, swap, drop, arrest or death. Handguns use one-handed relaxed/low-ready holding and two-handed aimed posture with appropriate IK and transition; longarms retain class-appropriate grips. Animation never authorizes an action or changes ammunition independently. Per-model audio includes distinct convincing discharge, mechanical reload, dry fire and relevant environmental response; pistols and shotguns must not share a weak pellet-like sound. Test attenuation, obstruction, indoor/outdoor mix and accessibility cues using original or appropriately licensed assets with internal asset IDs.

Provide locomotion sets for civilian, regular police, Regional Tactical, Military, Mafia/independent thug, clerk, tourist and vagrant contexts, with individual personality/fatigue/injury variations. Each supports natural walk/run starts, stops, turns, blending and weapon/equipment constraints, without faction-wide behavior overrides or foot sliding at the configured speeds. NPCs will be able to change pose profile with actual task and physical state. Player and NPC use the shared action resolver and compatible rigs.

Destruction is an atomic world-object transition: intact → damaged (if supported) → destroyed. At commit replace intact collision with the authored destroyed-state collider or remove it if no solid remains; debris has only its own valid collision. Invalidate cover, interaction anchors, navigation obstacles, reservations and security state, update both cameras and refresh navigation from changed geometry. Never leave an invisible intact blocking collider or stale interaction. Persist object state and reconstruct the correct collision on reload. Validate destroyed doors, breakable props and cover with player/NPC traversal, physics and concurrent interaction; do not remove valid structural collision unrelated to the destroyed object.

<a id="sec-4-18-12"></a>
#### 4.18.12. Logical architecture

| Component | Responsibility |
|---|---|
| CombatController | Inputs/AI requests, validation, arbitration and action state. |
| LocomotionController | Movement, stance, acceleration, facing and collision. |
| WeaponController | Fire, ammo, reload, spread, recoil and weapon operation. |
| MeleeController | Melee mode, contextual action filtering, attack phases, defense, counters, persistent grapples, ground states and target reservations. |
| CombatProfile service | Persistent discipline proficiencies, competencies, training receipts, technique eligibility and individual tactical preferences; references Personality for emotional state. |
| AnimationController | Layers, blend selection, synchronized markers, IK and warping. |
| DamageController | Damage, armor, injuries, resource changes and incapacitation. |
| PhysicsReactionController | Physical animation, impulses, ragdoll and recovery. |
| CoverController | Surface validation, stance, traversal and invalidation. |
| InventoryController | Canonical possession, slots, ownership and valid equipment transfer. |
| CombatAIController | Perception, utility decisions, communication and behavior. |
| CameraController | Viewpoint, aiming presentation and collision-aware feedback. |
| FocusController | Unlock, meter, time-scale requests and awareness feedback. |
| FeedbackController | Deduplicated sound, effects, vibration and HUD events. |

These names express responsibilities, not a requirement to create a new class for every listed responsibility if audited inherited code already provides them. Communicate through standardized commands/events and shared character state. Weapons, attacks, reactions, behavior weights and animation parameters belong in configurable data assets. DarkProject rules stay in the game layer; generic engine additions remain minimal and auditable.

<a id="sec-4-18-13"></a>
#### 4.18.13. Execution pipeline

**Input or AI decision → action validation → state transition → action execution → collision detection → damage resolution → animation/physics reaction → audiovisual feedback → state recovery.**

Gameplay logic is authoritative. Animation, physics and effects communicate the result. Precise contextual actions synchronize with validated timeline markers; no listener may award damage, ammunition or items independently. Use event/action IDs to prevent duplicate contacts and completion effects. Establish timings, transitions and physical parameters through iterative prototyping, measured input response and shared player/NPC test scenes.

<a id="sec-4-19"></a>
### 4.19. Crime, Police and Custody

**Subspecifications:** [Wanted/Heat System — unified warrant and enforcement](#sec-4-19-1) · [Police authority](#sec-4-19-2) · [Arrest, booking and destination](#sec-4-19-3) · [County Jail and State Prison](#sec-4-19-4) · [Death during pursuit, in custody or while fugitive](#sec-4-19-5) · [Bounded high-tier enforcement](#sec-4-19-6) · [Offense catalog and response scenario](#sec-4-19-7) · [Response behavior and command simulation](#sec-4-19-8) · [Death and Arrest Consequences](#sec-4-19-9) · [Wanted and Heat Engineering Integration](#sec-4-19-10) · [Custody and Recovery Algorithm](#sec-4-19-11)

<a id="sec-4-19-1"></a>
#### 4.19.1. Wanted/Heat System — unified warrant and enforcement

**Defining principle:** Escaping a pursuit ends the immediate danger, not necessarily the criminal consequences. Police act on information they have acquired, not the simulation's private knowledge of the offender.

| Component | Meaning | Lifetime |
|---|---|---|
| Wanted Level | Immediate response intensity, 0–6 stars | Active investigation/search/pursuit |
| Identification | Evidence linking an observed suspect to an incident and legal identity | Per attribute and case |
| Identification Heat | Operational relevance of acquired suspect descriptions and associations | Per evidence channel and case |
| Regional Heat (Heat) | Geographically distributed awareness and police activity | Temporary, decays independently |
| Officer awareness | Individual perception, suspicion and recognition | Per officer and encounter |
| Investigation | Evidence gathering, scene management and search objectives | Per incident |
| Warrant | Outstanding enforceable liability against a confirmed identity | Until legally resolved |
| Bounty | Outstanding financial liability and separately funded capture rewards | Until applicable obligation/reward is settled |
| Notoriety | Established public or institutional criminal reputation | Persistent historical state |

These dimensions are coordinated through a common case framework; they are not interchangeable player meters. Wanted severity determines the authorized response, identification Heat determines what is known about a suspect, and regional Heat determines local enforcement pressure. Neither Heat nor suspicion is a financial or custodial obligation. Private incident facts are accessible only to simulation and debugging; enforcement and public knowledge use authorized observations. Social Profile remains a separate conduct measure ([§4.17](#sec-4-17)).

<a id="sec-4-19-1-1"></a>
##### 4.19.1.1. Crime detection and identification

Building security observations and local recording deletion follow [§4.20.2](#sec-4-20-2)–[§4.20.3](#sec-4-20-3); already acquired evidence remains under Law. Every offense creates a stable incident record with time, district, offense category, severity, affected people/property and private ground truth. Civilian witnesses, officer observation, configured security observations and discovered evidence create reports linked to that incident. Duplicate reports do not create duplicate offenses. Undiscovered incidents create neither personal warrants nor automatic stars or public notoriety. An anonymous report can initiate a local investigation without identifying the player.

Evidence contains source, observed time, attribute, confidence, reliability and provenance. Track appearance, clothing, visible weapons, associates and recorded evidence independently. Vehicle descriptors are excluded from suspect identification Heat, including future transport expansion. Physical resemblance is not confirmed legal identity. Clothing or hairstyle changes update current visible attributes, not old evidence or confirmed warrants. Uncertain observations may be wrong; contradictory evidence can reduce confidence or clear a suspect. Confidence aggregation must avoid counting repeated copies of one report as independent corroboration.

| Identification stage | Enforcement meaning |
|---|---|
| Unknown Suspect | No sufficiently supported person link |
| Person of Interest | Weak link; questioning and investigation only |
| Suspected Offender | Supported link; search and authorized investigation; detention only on defined grounds |
| Confirmed Identity | Legal identity sufficiently established; liability decision still required |
| Warrant Issued | Authorized enforceable case against identified resident |

Stage progression is evidence-driven, not a timer. A warrant is a legal decision, not simply a confidence score. Direct observation of a qualifying offense can authorize immediate arrest under [§4.19.2](#sec-4-19-2) without waiting for a warrant. Store per-suspect evidence links; support clearing an incorrect suspect without deleting the incident. Use identity confidence 0–1: below .35 Unknown Suspect; .35 to below .65 Person of Interest; .65 to below .85 Suspected Offender; .85 or above Confirmed Identity only with an authorized legal-identity link. Warrant Issued requires the separate case decision in [§4.19.2](#sec-4-19-2). Confidence alone is not grounds for detention or arrest.

<a id="sec-4-19-1-2"></a>
##### 4.19.1.2. Wanted levels and pursuit

| Stars | Response |
|---|---|
| 0 | Passive: no active response against the suspect; warrants may remain |
| 1 | Investigation: local inquiry, warnings, questioning and qualifying minor arrests |
| 2 | Apprehension: active attempts to apprehend |
| 3 | Coordinated pursuit: multiple units and coordinated search |
| 4 | Tactical response: specialized units and interagency coordination |
| 5 | County emergency: city mobilization plus county Sheriff pursuit command and bounded deputy deployment |
| 6 | Military emergency: city and county Sheriff response continues, plus bounded island Military deployment under [§4.19.8.5](#sec-4-19-8-5) |

Stars represent authorized current response, not accumulated fines or a kill counter. Severity, corroborated reports, contact, available units and lawful grounds determine response. Unidentified incidents may have a district response. Display outlined incident stars when the response is known or reasonably apparent to the player and contextually relevant, even when police have no suspect description. This is an incident alert, not a declaration that police know the player committed the offense. No spawning omniscient officers next to the player. A single dispatcher allocates available units; overlapping cases share units and the HUD shows the highest applicable active tier, not summed stars.

| Pursuit state | Transition rule |
|---|---|
| Undetected | Private incident exists; credible discovery opens investigation |
| Investigating | Assess reports; acquire suspect evidence or close/clear the case |
| Searching | Supported suspect description or identity; no current contact |
| Pursuing | Authorized contact with suspected offender and grounds for pursuit |
| Containment | Expanded coordinated response when severity and resources justify it |
| Dormant | Active response ends for confirmed-identity cases; unresolved lawful obligations and regional Heat remain. Unidentified cases instead close under the terminal clearance rule. |
| Resolved | Applicable liability discharged or case cleared; historical record retained |

Loss of contact transitions pursuit to searching; a configurable search budget and absence of new information can end active response. New credible information or a valid warrant encounter can reactivate an eligible confirmed-identity case only; terminally closed unidentified cases cannot reactivate. Case lifecycle and pursuit state are separate fields: one case can be dormant while another is pursued. A completed arrest stops the associated pursuit but does not itself discharge all liability. Death and safehouse respawn clear transient contact references, not warrants or sentences; reevaluate response from actual knowledge at the recovery destination.

<a id="sec-4-19-1-3"></a>
##### 4.19.1.3. Heat, jurisdictions and world response

Each district has a bounded Heat value derived from reported severity, frequency, recency and identification confidence. Update on evidence events and the shared world clock; decay gradually toward baseline absent new activity. Heat affects available patrol assignments, scrutiny of known descriptions and temporary local restrictions. It cannot itself establish arrest grounds. Heat can remain while personal stars are zero and its expiration never clears a warrant. High Heat must not make ordinary residents automatically guilty.

A jurisdiction owns its case records, warrant priorities and agency assignments. Share authorized records by severity/priority through the same case IDs, not copied liabilities. Crossing a district or agency boundary never terminates pursuit artificially. Regional and statewide warrants, agency handoffs and bounded emergency responses use the jurisdiction catalog in [§3.1.1](#sec-3-1-1). Unavailable agencies do not supply officers or simulate invisible encounters.

Use actual scheduled NPC patrols and a bounded dispatcher. Significant known incidents can produce a news-style notification and a temporary shop closure or restriction; expiry restores normal behavior. Paradiso includes the tactical response and bounded restrictions needed for tiers 4–6. Later expansion adds specialized investigations, additional agencies and broad regional lockdowns. Civilian reactions and recognition depend on available knowledge, not private crimes. Keep at least one accessible recovery and essential-service path during initial game restrictions.

<a id="sec-4-19-1-4"></a>
##### 4.19.1.4. Witness perception and reporting

Use the shared resident perception, personality, memory and task systems. A witness perceives an event through sight, sound or a configured sensor; assesses danger and willingness to intervene; then chooses a reaction such as leaving, seeking assistance, reporting, or cooperating with an officer. A witness may know only the incident location or sound, not its perpetrator. Reports carry observation time, report time, observed attributes, confidence and source lineage. Reporting and dispatch are asynchronous simulation events with configurable processing and travel delays. Failed or interrupted reports do not reach dispatch unless another valid channel does. Resolve civilian willingness, threat recovery, feasible retreat and weighted report selection through [§4.10](#sec-4-10); selection alone is not a delivered report. Discovery of a scene can open a case after the event; do not manufacture a witness or identity link from ground truth.

<a id="sec-4-19-1-5"></a>
##### 4.19.1.5. Identification Heat and friendly NPC associations

Maintain five independently exposed identification channels, with evidence-level confidence, freshness, provenance and operational relevance. The UI describes only communicated or reasonably apparent knowledge; the internal values are not necessarily visible to the player.

| Channel | Observable evidence |
|---|---|
| Appearance | Visible face/body characteristics, hair, facial hair, tattoos and other authored appearance tags. |
| Clothing | Observable garment categories, colors, accessories and outfit signatures derived from [§4.1.1](#sec-4-1-1) equipment. |
| Weapon | Observed weapon characteristics and incident association; concealed items are unavailable to ordinary visual perception. |
| Accomplice / associate | Any friendly, allied, recruited, following or accompanying NPC observed with the player during an incident, regardless of faction or playable status. |
| Surveillance | Recorded observations from configured security systems; a source of corroboration for the other channels, not an automatic duplicate confidence bonus. |

Use authored metadata and observation snapshots rather than requiring facial-recognition ML. Distinguish an unknown subject description from a legal resident ID. A friendly NPC may be independently recognized while the player remains unknown, or vice versa. Mere proximity, friendship or membership does not establish criminal participation; record observed association separately from evidence of an offense. Each NPC has independent case links, Heat, legal grounds and disposition. Dismissal, recruitment changes, separation or custody do not erase historical associations. Never expose the player's private relationship graph to investigators.

<a id="sec-4-19-1-6"></a>
##### 4.19.1.6. Case-scoped identifiers and terminal unidentified clearance

For each active case, expose communicated/observable identifier rows: legal identity (unknown or confirmed), accomplice association, headwear, top, outerwear, legwear, mask, eyewear and CCTV. Appearance and weapon observations remain internal case evidence where lawfully acquired; no cross-case matching of closed unidentified item signatures. Clothing slots are separately matched to current observable equipment; unknown/occluded fields contribute no match. Changing a garment or removing a mask/eyewear/headwear changes current observable matches, not acquired records. Separating from allies removes current co-presence matching, not historical association. Destroying/deleting uncollected recordings invalidates that source; acquired evidence survives only according to its case lifecycle. A destroyed camera stops future capture; separately stored recordings require their own valid deletion action. CCTV row distinguishes unavailable, recorded, acquired and unavailable-after-deletion when known. Never reveal a secret recording or unknown police knowledge via HUD. Render known identifiers as active/matched, no current match, or unknown, with text/icon alternatives; use one displayed case chosen by existing phase/tier priority, not a merged global suspect profile.

When the last active investigation/search/pursuit objective for a case ends and the relevant offender has no confirmed legal identity, commit terminal status ClosedUnidentified. Atomically clear operational descriptions, item/weapon signatures, association links, footage-derived recognition links, candidate scores, per-officer recognition memory and dispatch targeting references for that offender/case. Retain only a non-enforceable anonymous incident summary (offense category, district, time, response and aggregate outcome); retain independently lawful evidence/ownership records for other confirmed offenders or existing unrelated cases without a usable link back to this unidentified offender. Private simulation/debug audit may retain event IDs for deduplication only; recognition, warrants, future cases, reputation, dispatch, witness questioning, HUD and evidence queries cannot retrieve or reconstruct closed identifiers. Apply a persistent case-offender closure tombstone to suppress late reports, cached observations, copied recordings and save/load resurrection. For a mixed case, close the unidentified branch independently while confirmed branches continue. Do not erase independently confirmed warrants, fines, sentences, property ownership or fugitive status. New crimes create new case IDs and independent observations; they cannot reuse closed-case identifiers. Anonymous district Heat may remain but carries no suspect signature. A known identity is never cleared solely by ending a search. This terminal rule applies to NPCs and players alike.

<a id="sec-4-19-1-7"></a>
##### 4.19.1.7. Crime scene, evidence gathering and investigation

A reported incident opens an investigation even without a known suspect. Assign actual officers to scene assessment, securing the area, witness interviews, inspection of configured evidence objects, review of available recordings, report preparation and authorized handoff to dispatch. These tasks must have observable progress and completion criteria. Evidence may include witness statements, direct observations, recorded footage, damaged property, recovered items and authored physical traces. Physical items use canonical inventory/evidence custody; observations are records, not cloned items. Emergency-service and civilian tasks react to the scene independently of player proximity.

Evidence lifecycle: observed → reported/collected → evaluated → corroborated or disputed → associated with a candidate → confirmed where justified → archived or expired; terminal unidentified closure removes operational identifiers instead of retaining a searchable archive. A disputed record can be corrected or excluded without deleting its audit history. Store source lineage to prevent repeated reports or footage-derived descriptions from multiplying confidence. Use explicit permissions for searches, inspection and seizure ([§4.19.2](#sec-4-19-2)). Unknown, partial and developed descriptions are investigation substates; Person of Interest, Suspected Offender, Confirmed Identity and Warrant Issued retain their existing legal meanings. Operational recognition of a suspect is distinct from knowing their legal name or issuing a warrant.

Investigation objectives continue while the player is elsewhere or a district is unloaded; abstract progress must consume scheduled personnel time and available evidence, not invent proof. Investigations may clear incorrect candidates or progress to lawful enforcement. Once an unidentified incident’s entire active investigation/search ends, terminally close it under [§4.19.1](#sec-4-19-1); it cannot remain an enforceable dormant case. A high-severity scene can retain four outlined stars while officers gather evidence and no one has identified the player.

<a id="sec-4-19-1-8"></a>
##### 4.19.1.8. Dynamic police perimeters

Perimeters are case-linked world-space records, not circles attached to the player's hidden position. Each contains a stable ID, type, district, geometry/sector references, source observations, status, assigned units, access policy, expiry and revision. Geometry may use authored areas or navigation sectors; multiple perimeters can overlap and update independently.

| Perimeter | Purpose |
|---|---|
| Crime scene | Protect the incident location and support evidence and witness tasks. |
| Investigation | Define a broader area of authorized investigative work. |
| Containment | Support a bounded coordinated response and configured local access restrictions. |
| Active search | Represent a search area based on acquired observations and assigned objectives. |
| Residual Heat | Represent persistent local awareness after immediate operations end. |

Perimeter creation, expansion, contraction, merging and expiry must be justified by case information, operational needs and available resources. Entering a perimeter alone never establishes identity, guilt or arrest grounds. Restrictions require explicit authority, expiry and accessible essential-service/recovery routes. Officers and civilians react through normal task/access systems; the player officer may inspect and manage authorized assignments through Duty. Maps show only communicated or reasonably apparent areas, not hidden search plans or exact officer positions. Scene, containment and search perimeters can end independently; residual Heat never clears a warrant or assessed Bounty.

<a id="sec-4-19-1-9"></a>
##### 4.19.1.9. Officer awareness and recognition

Maintain local officer observation memory and a shared authorized case-information store. Individual awareness stages: unaware → observant → suspicious → investigating → recognized → engaged → contact lost. Officers may differ in attention, experience, fitness, discipline and investigative competence; use data-driven archetypes within the same AI framework. Recognition compares currently observable attributes against available descriptions using weighted reliability, distinctiveness, corroboration and temporal accumulation. Missing attributes are unknown, not mismatches; contradictory observations can lower confidence. Require appropriate evidence and grounds before detention, arrest or force; recognition alone is not automatic authority. Use separate thresholds and hysteresis to avoid flicker. Dispatch distributes updates through explicit communication events; one officer's recognition does not grant every other officer direct visual contact.

Keep identity confidence, incident association confidence, location confidence, officer awareness and response severity separate. A known legal identity may have no current location; a directly observed offender may be lawfully apprehended without a previously confirmed name. Suspicion cannot silently create a warrant, fine or Bounty.

<a id="sec-4-19-1-10"></a>
##### 4.19.1.10. Operational phase and star presentation contract

The star count is the authorized incident response tier; visual state is a separate projection of the relevant operational phase. A four-star investigation is not necessarily a four-star pursuit. Six slots remain the existing HUD maximum.

| Phase | Presentation | Meaning |
|---|---|---|
| Undetected / no active response | Hidden/inactive | No known active incident response. |
| Unknown-suspect investigation | Outlined (e.g. ☆☆☆☆) | Four-star incident response with no confirmed suspect; scene, evidence and perimeter work can proceed. |
| Description developed / searching before confirmed contact | Gray or partially filled | Relevant descriptions exist but the player has not been positively recognized in an authorized encounter. |
| Direct enforcement / pursuit | Filled white (e.g. ★★★★) | Confirmed operational contact and authorized enforcement; surrender or arrest may follow without a chase. |
| Lost-contact active search | Flashing at the same tier | Previously established contact is lost; search objectives remain active. |
| Dormant / residual Heat | Separate red non-star indicator labeled Heat when expanded | No active wanted tier; anonymous regional pressure or confirmed-identity lawful records may remain, never closed unidentified descriptions. Never use regional Heat as custody-routing or pursuit evidence. |
| Resolved | Hidden unless another case applies | Active response ends; lawful historical records remain. |

Track whether a suspect had confirmed contact before search so pre-contact investigation is visually distinct from lost-contact search. Containment is a coordination mode and may coexist with investigation or search; only authorized containment targeting the player qualifies as active pursuit for [§4.19.5](#sec-4-19-5). Direct non-pursuit engagement uses an explicit contact/authority flag and does not by itself trigger pursuit-death recovery. For multiple cases, select the highest applicable known response and display its phase; break ties by direct engagement, lost-contact search, developed description, then unknown investigation. Keep incident alerts explicitly labeled as local when personal association is unknown. The UI must never reveal a secret incident or evidence merely because the player actually committed it. Provide text and non-color alternatives and reduced-flash accessibility. A phase change does not by itself change the tier or recorded peak.

<a id="sec-4-19-1-11"></a>
##### 4.19.1.11. Dispatch, search and residual persistence

Separate strategic dispatch, squad/task coordination and individual officer execution. Use finite patrol/tactical/reserve rosters, incident priority, travel cost, availability, capabilities and authorized objectives. Assign investigation, scene, perimeter and search tasks through the existing NPC task system. Release or reassign units when objectives complete; support concurrent unrelated NPC incidents without unlimited resources. Response delay and resource exhaustion are legitimate simulation outcomes. The authorized tier and historical peak do not depend on actual arrival count.

Track acquired observations and location confidence only within authorized law knowledge. Loss of contact changes direct enforcement into search; credible contact can restore it while the case is active. Search tasks have owners, expiry and completion. Default budget is 30 action seconds per peak tier without new credible observation. When all active case objectives finish or expire, apply terminal unidentified closure if legal identity was never confirmed; otherwise transition to dormant or resolved as appropriate. Regional Heat may survive as anonymous district pressure. No decay, clothing change, boundary crossing or reload settles assessed fines, confirmed warrants or sentences.

<a id="sec-4-19-1-12"></a>
##### 4.19.1.12. Warrants, bounty and notoriety

A warrant stores ID, linked offense/case IDs, confirmed suspect ID, severity, evidence references, issuing jurisdiction, enforcement scope/priority, financial obligation references, issue time and status. Authorized issuance requires configured evidence and offense grounds. Multiple cases can produce separate warrants; deduplicate the same offense/penalty. Status: outstanding, stayed/under review, in custody pending disposition, resolved or voided. Only valid resolution changes enforceability. A dormant warrant may trigger a later encounter when officers lawfully identify the resident.

Bounty displays the sum of outstanding assessed fines and damage liabilities; a public capture reward is a separately labeled, funded obligation, not an additional suspect debt. Minor cases may be payable without custody; serious cases can require custody even after payment. Payment explicitly allocates to obligation IDs, uses Checking as a legal payment (not retail), never automatically draws Savings, and records outstanding amounts if insufficient. Capture rewards, when enabled, pay only once from a declared public budget after authorized capture; no automatic extra playable role or vigilante authority. Defer reward collection in Paradiso; preserve the schema and separate display.

Notoriety accumulates from confirmed and communicated events, outstanding warrants and high-profile known incidents. Store institutional and public knowledge separately; historical reputation may persist after resolution. No increase from secret wrongdoing alone. Recognition, civilian reactions and news use the corresponding knowledge scope. Avoid global automatic recognition or infinite compounding from repeatedly loading a save.

<a id="sec-4-19-1-13"></a>
##### 4.19.1.13. Resolution and UI

Warnings close eligible incidents; citations create assessed obligations; surrender or formal arrest initiates booking and applicable disposition. Custodial liability resolves after authorized sentence completion/discharge, not simply upon entering jail. Serious cases can retain both unpaid financial and custodial obligations; resolving one does not settle another. Case clearance/voiding removes erroneous active liability without erasing the audit trail. Escape creates a new incident when observed/discovered and preserves remaining custody obligations. Historical records persist through death, travel, time and reload, subject to terminal unidentified closure and its anonymous-only history rule.

The contextual HUD shows six star positions when a known response exists: outlined for unknown-suspect investigation, partially filled/gray for a developed description without confirmed contact, filled white for authorized direct engagement, flashing for active lost-contact search, and a separate red residual-Heat indicator when active response ends; text/icon alternatives distinguish states. Known identification attributes, warrant alerts and assessed bounty appear only when communicated or reasonably apparent. Map overlays show known search areas, active pursuit areas and residual Heat with distinct patterns/labels, never precise hidden officer locations or undisclosed evidence. A phone Legal panel lists communicated warrants, balances and history; officers have authorized case access via Duty. Retract the active star row at zero active response; the residual-Heat marker remains visible for five seconds after relevant changes and is available in the Legal panel thereafter; passive warrant detail remains in the Legal panel.

<a id="sec-4-19-1-14"></a>
##### 4.19.1.14. Paradiso implementation boundary

Implement all case/identity/warrant/Heat/bounty/notoriety data contracts now; demonstrate 0–6 stars with a bounded dispatcher, one island Regional Tactical Team of eight dual-role tactical-qualified officers drawn from the city departments ([§4.19.8.1](#sec-4-19-8-1)), all configured districts and city/county jurisdiction handoffs. Low-level coordination must work with two units; higher tiers draw from explicit reserve rosters and entry points, never infinite nearby spawning. Levels 4–6 are playable requirements. Use the existing Law Enforcement squads, the separately joinable Military service and an explicit state-custody service; city departments and county sheriff offices are Law Enforcement agencies, not additional formal factions. Tactical units, reinforcements, search coordination and prison transfer must function; finished art is required. Regional/statewide labels describe dispatch escalation and custody scope, not geography outside Paradiso. Include one anonymous report, one corroboration, one incorrect suspect clearance, one persistent warrant, one fine-only resolution and one serious custodial resolution. Use existing witness, NPC task, inventory, time, map and persistence infrastructure. No separate legal simulation engine.

<a id="sec-4-19-2"></a>
#### 4.19.2. Police authority

NPC and player officers use the same permissions and case checks. A badge does not grant unrestricted inventory access, violence, confiscation or detention. An officer can respond to reports, speak with witnesses, inspect authorized evidence, issue fines, detain when grounds exist and book an eligible suspect. An arrest must reference defined grounds and a valid case or directly observed qualifying offense. A suspect can be cleared; resolving one case does not automatically erase other cases.

**Arrest evidence gate:** A direct qualifying observation or sufficient case evidence enables arrest; lower-confidence information enables investigation but not arrest. A case UI displays known grounds, not hidden facts. Searches and confiscation require explicit authorization state (such as valid booking or consent). Invalid police actions are rejected or recorded as misconduct, depending on whether the game allows the action physically. NPCs and authorized supervisors can report and investigate misconduct. Initial arrest evidence gate: one directly observed qualifying act by an authorized officer with confidence ≥.85 and uninterrupted identification of the observed actor (a legal name is not required), or a case with confirmed identity ≥.85, at least two independent corroborating observation/evidence lineages each ≥.65, and an authorized case disposition. Conflicting credible evidence blocks arrest pending review. Searches require explicit consent, booking authority or a scoped authorized search order. Penalties follow [§4.19.7](#sec-4-19-7); no additional inferred penalties.

Fines create a payment obligation; payment posts to the government collection account ([§4.6.5](#sec-4-6-5)) and settles the applicable fine but does not undo remembered wrongdoing or unrelated charges. Confiscated property is transferred into recorded evidence custody or marked forfeited under the offense rules; it does not become an officer's personal loot. Police equipment access requires current membership, rank, duty authorization and the relevant issue record.

<a id="sec-4-19-3"></a>
#### 4.19.3. Arrest, booking and destination

A temporary stop, investigative detention, restraint and completed formal arrest are distinct states. Only completed formal arrest applies the arrest financial consequences. Booking continues the same arrest event and must not apply them again. A fine-only disposition can end without a custodial sentence; custody routing applies when custody is required.

Maintain an incident-linked **peak warranted response tier**. It increases only when the legal/dispatch resolver authorizes a higher response for that incident; actual unit arrival is not required. It never decreases when contact is lost or current stars decay. Do not store the lifetime maximum of the entire character. An officer cannot increase this value simply by displaying a higher HUD alert.

At apprehension, freeze a BookingSnapshot containing the arrest event ID, qualifying incidents/cases, evidence and identity links, outstanding enforceable custody obligations, and the maximum peak tier among those cases. Resolved or voided incidents do not count. A warrant arrest at zero current stars uses the recorded peak of the unresolved warrant incident. Unknown private crimes cannot be added to the snapshot. For an enforceable case that never had an active pursuit, derive and record its initial warranted response tier from its offense rules when enforcement is authorized.

| Booking tier | Destination |
|---|---|
| 1–3 | County Jail |
| 4–6 | State Prison |

Existing unserved prison custody takes precedence over a new lower-tier incident. Several unresolved incidents use the highest qualifying tier, not the sum of their stars. The snapshot fixes destination for that booking; subsequently adjudicated charges can trigger a separate authorized transfer. Cooling down a four-star pursuit before surrendering cannot reduce it to County Jail.

Formal arrest disposes of the carried currency lots contributing to Pocket Cash once and assesses the configured arrest fee once, settles from available Checking and records any shortfall as a persistent obligation. Secure possessions using canonical item IDs. Legitimate carried guns enter their appropriate owned locker unless evidence rules require seizure. Contraband, stolen property and case evidence enter evidence custody or forfeiture under configured legal rules. Remaining legitimate items enter a personal custody container. Every move records owner, current location, custody authority and disposition; equipment and hotbar projections update from those moves. A firearm already held as evidence cannot also be returned to a gunstore locker.

Booking assigns a facility, custody record, charge-linked sentence obligations, permitted uniform/equipment and a validated spawn position. Issue a facility uniform as actual equipment; keep the resident's legal garments in personal custody. Inventory restrictions, facility doors and guard behavior use custody permissions. No invisible replacement outfit or duplicate resident is created.

<a id="sec-4-19-4"></a>
#### 4.19.4. County Jail and State Prison

Both facilities are playable interiors with booking, secure storage, cells, guards, common space, food/rest access, three optional work activities and release processing. County Jail has smaller work areas and lighter workloads; State Prison has larger work areas, stronger access restrictions and a separate routine. Both facilities have dedicated kitchen, laundry and janitorial stations, with distinct custody rules and destinations.

| State | Available transition |
|---|---|
| Detained | Investigate; release or complete formal arrest on valid grounds. |
| Arrested / booking | Apply arrest once; secure possessions; calculate applicable sentence and facility. |
| Incarcerated | Serve time, use permitted interactions, sleep under facility policy, work or attempt escape. |
| Release eligible | Complete discharge; return permitted possessions; settle the served custody obligations. |
| Escaped / fugitive | Preserve remaining sentence; generate an escape incident when observed/discovered. |
| Recaptured | Resume unserved obligations and add new adjudicated sentences without restarting served time. |

**Approved initial pacing:** County Jail sentences are 3–10 active gameplay minutes and may be slept through or shortened by facility work. State Prison sentences are 10–20 active gameplay minutes and must be served through active custody, with optional facility work to shorten the sentence. Prison sleep never skips sentence time. Values remain configurable for playtesting.

Each sentence stores its initial duration, served active seconds, credited seconds, outstanding seconds and linked offense IDs. The incarceration clock is not wall-clock time. Active service advances only while gameplay simulation is running and the resident is lawfully incarcerated. Pause, ordinary modal menus, offline time, escape and mission cinematics do not serve time. A facility work activity in either facility advances normal active service while it runs; completion can add its explicit separate credit. Credits cannot make the remaining duration negative.

**Initial sentence table:** qualifying low-tier assault begins at 3 minutes; serious tier-3 violence begins at 6; tier-4/5/6 incidents begin at 10/15/20 prison minutes. Offense definitions determine grounds and penalties; stars route custody but are not sufficient proof of any offense. Combine new charges for one booking by adding their durations, capped at 10 jail or 20 prison minutes. Previously outstanding sentence time is carried separately and is not erased by that cap. A newly adjudicated escape offense adds a working 3 minutes to the applicable obligation; repeated offenses can therefore extend a stay beyond the initial ranges. Minor theft can remain a $100 citation rather than automatic custody. Legal values are configurable balance parameters.

**Jail sleep contract:** At an available bed, show remaining sentence and the proposed world-clock advance. A selected sleep-to-release action fast-forwards the equivalent simulation duration, processes due world events, and credits only time successfully spent in lawful jail custody. At the default clock, one real active minute corresponds to 48 in-game minutes. Process scheduled events in order; a new charge, transfer, escape, facility incident or other interrupting event stops the advance at that boundary and recalculates the remaining time. The transition, processed world events and sentence credit must be checkpointed together. No full sentence credit before the world has advanced. Sleeping until release does not freeze rent, wages, store schedules or faction operations.

**Prison sleep contract:** Rest can restore needs and advance ordinary world time, but accelerated sleep grants zero sentence credit. Show that fact before confirmation. Players will be able to choose active recreation or labor to progress their sentence. Food, rest and medical access must make the sentence survivable without compulsory purchases.

**Facility work:** Tray Rush, Spin Cycle and Clean Sweep are available in both facilities at their respective workstations. All work is elective, earns no personal money and applies fixed bonus sentence credit only on passing completion. The complete activity rules appear in §[§4.19.4.2](#sec-4-19-4-2)–[§4.19.4.7](#sec-4-19-4-7).

**Escape:** Each facility requires one designed escape opportunity with prerequisites, a meaningful choice and a failure outcome. Use facility events or character interactions; no geometry exploits or unrestricted exit prompts. Escape pauses sentence service and preserves belongings in custody. Failed attempts can create new observed incidents. While incarcerated, death, menu use and reload never clear custody or provide a safehouse exit. After a committed escape, [§4.19.5](#sec-4-19-5) governs recovery.

**Discharge:** Resolve only served custody obligations, remove facility-issued items, return legitimate possessions through a capacity-checked handover and restore normal access. Unpaid fines, other warrants, employment consequences and informed memories remain. If the player cannot carry everything, retain the remainder in a clearly identified reclaim container; never drop or delete overflow. Check all outstanding custody obligations before release. A valid newly adjudicated sentence prevents final discharge.

<a id="sec-4-19-4-1"></a>
##### 4.19.4.1. Physical custody state and prison interaction contract

Authoritative CustodyPresence is Free, Detained, Booking, Incarcerated, ReleaseEligible, EscapedFugitive, RecaptureBooking or Discharged. Sentence obligations are separate. Only committed booking, legal transfer, committed recapture or in-custody recovery may set a custody spawn destination. Successful authored escape commits EscapedFugitive, clears facility residency/spawn lock, releases custody-only task reservations and pauses service; physical exit uses a valid map-configured transition. Escape detection creates the applicable incident only when observed/discovered. No update loop may relocate based on remaining sentence, wanted peak, prior facility or a stale spawn marker. Reload outside custody restores actual saved location and state. A failed escape remains incarcerated without double charges; recapture requires lawful grounds and committed booking, resumes remaining time and adjudicates new charges once. A completed discharge clears facility lock and restores permitted belongings. State Prison and County Jail each expose functioning KLASP interactions with guards, beds, meals, storage/reclaim, permitted doors, release and a configured escape opportunity; Both facilities expose all three workstations and permitted cleaning areas. Validate actual interactions, correct prompts, access checks and navigation, not merely interior existence. Keep prison and jail distinct in map data; use shared systems with facility-specific configuration.

<a id="sec-4-19-4-2"></a>
##### 4.19.4.2. Facility work: Tray Rush, Spin Cycle and Clean Sweep

Both facilities offer three repeatable, optional work activities exclusively to incarcerated residents. Tray Rush is a meal assembly arcade game; Spin Cycle is a laundry production-line arcade game; Clean Sweep is physical litter collection using KLASP. Each facility uses the same rules, controls and state machines with its own configuration. The player walks to the appropriate workstation and selects Start Work. Stations are available 24 hours without supervisor permission, appointment, unlock, work schedule or monetary charge. Normal custody access, health, restraint and emergency restrictions still apply; a resident must be Incarcerated in that facility, with outstanding sentence time and no other active work session. Each facility has one player-accessible kitchen counter, one laundry control station and one janitorial supply/assignment anchor. NPC work animations never make these player stations unavailable during ordinary operation. No civilian employment, wage, Union bonus, inventory reward or employment agreement is created by these activities.

| Parameter | County Jail | State Prison |
|---|---:|---:|
| Bonus per passing session | 60 custody seconds | 120 custody seconds |
| Kitchen/laundry active duration | 45 seconds | 60 seconds |
| Cleaning expected duration | 45 seconds | 60–90 seconds |
| Cleaning hard time limit | None | None |
| Minimum kitchen/laundry accuracy | 80% | 80% |

The kitchen and laundry use a full-screen, colorful arcade interface with a fixed, readable layout, large illustrated targets, immediate sound/animation feedback, score, progress, timer and streak display. The actual resident remains at the workstation in a working pose. Preparation and final results use the ordinary modal pause policy; pressing Start transfers input ownership to the active minigame and resumes normal world time and unscaled custody service. Menus never serve time. Active GUI sessions suppress movement, combat and unrelated interaction input; Clean Sweep retains ordinary physical movement and contextual input. The player will be able to cancel at any time. Damage, restraint, loss of authorized access, facility transfer, escape, death and release eligibility end the active session safely; normal active time already served is retained. No work is required for discharge. If the sentence reaches zero before work finishes, cancel unfinished work and begin release at the next safe action boundary; if a valid completion and final active service occur in the same simulation step, record the completion once and cap credit to the remaining sentence after active service.

Use input-independent semantic actions for mouse, keyboard and controller: selection, confirm, cancel, navigation and optional drag-and-drop. Every drag operation has a select-then-place equivalent. No required color-only cues, rapid alternating button presses or cursor precision; icons, labels and shapes identify food and garment categories. A per-session assisted setting preserves duration, workload, accuracy and credit. It disables order expiration, enables a preview of valid placement targets, and substitutes single-confirm folding for multi-step folding. It does not assemble trays, move loads or dispose of trash automatically. Record assisted and standard personal bests separately; both receive identical passing credit.

**NPC activity:** Inmates and staff may be seen carrying trays, operating machines, folding clothes, picking up litter and disposing of it. Schedule up to one background worker per kitchen and laundry zone in Jail and two per zone in Prison; up to one ambient cleaner in Jail and two in Prison, selected from willing eligible existing residents. Evaluate task availability every 30 action seconds; work in 20–40 second bounded animation/task cycles, then return to the normal activity planner. NPCs do not play the arcade UI, receive player scores or bonus sentence credit, or claim the player's reserved loads/orders/trash. Their background gestures do not produce inventory, funds or phantom deliveries. Any actual prop pickup/disposal uses the same physical-object contract as the player. Workstation animations and occupied background work anchors are separate from the player interaction anchor; reserve physical anchors to prevent overlapping actors. Existing custody, navigation and activity priorities govern interruptions.

<a id="sec-4-19-4-3"></a>
##### 4.19.4.3. Tray Rush — kitchen and food service

**Objective:** Assemble accurate meal trays from order tickets. Each ticket identifies its requested food in distinct compartments. Select a ticket, fill the corresponding tray by selecting illustrated ingredients, then Serve. The tray automatically receives the selected ingredient in its category slot; selecting another ingredient in that category replaces it, and selecting a filled slot clears it. A single active tray belongs to the selected ticket; switching tickets preserves its unsubmitted contents. Incorrect or incomplete trays may be submitted deliberately and count as one failed order. Tickets have independent patience timers; a timed-out ticket counts as one failure and discards its unsubmitted tray. A new ticket replaces a completed or expired one after 0.35 active seconds if session time remains. No input can submit twice during the 0.25-second serve feedback; other tickets remain selectable. No food selection animation blocks input for more than 0.12 seconds.

| Parameter | County Jail | State Prison |
|---|---:|---:|
| Duration (active seconds) | 45 | 60 |
| Correct trays required | 8 | 12 |
| Simultaneous tickets | 2 | 3 |
| Ingredient choices | 8 | 14 |
| Required compartments | 3 | 3 or 4 |
| Ticket patience (active seconds) | 15 | 12 |
| Maximum streak multiplier | 3 | 5 |

| Compartment | Jail selection | Prison selection |
|---|---|---|
| Main | Meatloaf, chicken | Meatloaf, chicken, fish, beans |
| Side | Rice, potatoes | Rice, potatoes, pasta |
| Vegetable/extra | Carrots, broccoli | Carrots, broccoli, green beans, apple |
| Drink | Water, milk | Water, milk, juice |

Jail tickets require main, side and drink; alternate tickets replace the side with a vegetable/extra, starting with side on ticket 1. Prison odd-numbered tickets require main, side and drink; even-numbered tickets require all four categories. Generate ticket contents from a saved session seed, uniformly selecting one eligible ingredient per required category; if the new combination equals the previous ticket, advance the first category by one catalog position. No unsupported ingredient or impossible request. Start with the full ticket queue. The ingredient bar uses the listed category order and within-category catalog order. Empty optional slots must remain empty for a correct submission. The queue and recipe state are deterministic across UI refreshes. Display a shrinking patience bar and a final three-second warning, except in assisted mode.

On correct serve, increment completed count and consecutive correct streak. Multiplier = min(facility cap, 1 + floor(streak / 3)); add 100 × multiplier points plus 25 if strictly more than half the original patience remains (standard mode only). An incorrect submission or expired ticket resets streak to zero and adds one failure, with no points. Editing a tray is free. Accuracy = correct / (correct + failed) × 100; zero evaluated tickets means 0%. Tickets still pending at the hard session deadline are discarded without adding failures; an input timestamped at or after the deadline cannot serve. Finalize at the deadline, even if the minimum is reached early. Pass when correct ≥ target and 5 × correct ≥ 4 × (correct + failed). All point calculations use integers; display accuracy rounded to one decimal, but use exact integer comparisons for eligibility.

The kitchen is an institutional service, not a retail shop. Order tickets are facility meal requisitions. Reserve one funded service portion per generated ticket (one portion covers its requested meal); a correct or incorrect served tray consumes its reserved portion exactly once as delivered or waste. Expired/canceled unserved tickets return the reserved portion. Food illustrations and tray slots are session state, not personal inventory items. Facility meal supply is funded through custody operations; replenish the work reserve through a scheduled institutional supply posting, not player cash. Each station keeps at least 64 funded service portions available for a new session; reserve up to 64 from existing stock at start and return unused stock on completion. Stop issuing new tickets after the reserved supply is exhausted; this does not end the timer. Each portion costs $1 from the custody operating account to the configured institutional supplier, with no additional personal charge. Essential service funding includes this line; no new funds on a low-balance trigger. If the reserve is exceptionally unavailable, the workstation explains the shortage and permits the other work activities. Provision a dedicated initial reserve of 1,280 Jail and 1,920 Prison service portions, with the same quantities replenished at 00:00 each world day up to those caps; account for these quantities and utility reserves in the scheduled essential custody operating budget. The facility maintains sufficient stocked capacity for ordinary repeat play. No saleable meal, retail transaction, hunger recovery or food buff is granted to the worker by the GUI.

<a id="sec-4-19-4-4"></a>
##### 4.19.4.4. Spin Cycle — laundry service

**Objective:** Sort dirty garments, run compatible wash and dry batches, then fold and dispatch completed loads. The interface shows incoming items, labeled baskets, machine state/timers, folding station and dispatch progress. Operations run concurrently; the player chooses what to handle next, rather than waiting at a single machine.

| Parameter | County Jail | State Prison |
|---|---:|---:|
| Active duration (seconds) | 45 | 60 |
| Categories | Whites, Uniforms | Whites, Colors, Uniforms, Linens |
| Washers / dryers | 2 / 2 | 3 / 3 |
| Garments per load | 3 | 4 |
| Wash cycle (seconds) | 5 | 7 |
| Dry cycle (seconds) | 4 | 6 |
| Folding confirms per garment | 1 | 2 |
| Completed loads required | 4 | 6 |
| Streak cap | 3 | 5 |
| Initial load supply | 8 loads (24 garments) | 12 loads (48 garments) |

Generate the complete dirty workload before start from a saved seed. Each Jail category receives four full loads; each Prison category receives three full loads. Shuffle garment order with a saved deterministic shuffle; the first six incoming items are visible, and the next item enters immediately after sorting. Player may select any visible garment and a basket; a correct sort moves it into that basket. Each basket holds two full loads. Incorrect sorting is rejected, leaves the garment available and counts one sorting error. A valid basket can load exactly one full batch into an idle washer with one selection/confirm operation. Wrong-category or insufficient-quantity attempts are blocked without starting a cycle. All operations have a 0.15-second same-control debounce; distinct machine actions may be taken while another machine animates.

Washer states: Idle → Washing → ReadyWet → Idle. Select a ready washer and an idle dryer to move its batch and start drying. Dryer states: Idle → Drying → ReadyDry → Idle. Select ReadyDry to transfer the entire load to the folding queue, which holds up to three loads. Machine cycles use active session seconds and finish even while the player sorts or folds. Full machines wait indefinitely at Ready; no spoilage or hidden countdown. A full destination blocks transfer without loss. A folded garment is marked once; select a batch in the folding queue and confirm each indicated fold. Jail uses one confirm per garment; Prison uses two successive distinct confirmed fold steps (left/right visual folds), using one confirm control. Assisted mode uses one confirm in both facilities. After every garment is folded, select Dispatch to move the full batch into clean storage and count one completed load. Dispatch never creates extra garments.

A correctly dispatched load adds 200 × min(facility cap, 1 + floor(clean-load streak / 2)) + 50 full-load bonus points. A sorting error resets the streak; successful dispatch increments it. Accuracy is correct sorts / (correct sorts + sorting errors); zero attempts means 0%. Valid sorting counts once per garment, including sorted garments in unfinished loads. Pass at deadline if completed loads ≥ target and 5 × correct sorts ≥ 4 × (correct sorts + sorting errors). No credit for partial load completion; unfinished loads do not count as failures. Deadline processing uses the same timestamp rule as kitchen. Sorting, washing, drying, folding and dispatch have distinct readable animations and sounds; none overrides the state machine or timer.

Laundry garments are facility-owned non-wearable service units (whites: shirts/socks; colors: colored shirts/trousers; uniforms: inmate/work uniforms; linens: sheets/towels). They cannot be taken into the player's inventory. The facility maintains at least 24/48 eligible dirty units for the next session, separate from issued/equipped clothing. Reserve actual units by batch/garment ID; on session end, dispatched units remain clean, unfinished dry/wet units return to the corresponding facility processing queue, unsorted units return dirty. A background service task completes pending loads and returns units to circulation through an explicit laundry-use cycle; after dispatch, a clean unit becomes dirty only at a recorded use event (initial 5 world-minute institutional turnover). Maintain a rotating facility reserve of 240 Jail / 480 Prison units at provisioning, funded at $1 per unit, with no reuse of a unit reserved by another session. Washing and drying consume one funded utility service unit per started cycle at $1 per unit from custody operating funds; reserve 16 Jail / 24 Prison utility units at start, release unused units. Provision 320 Jail / 480 Prison utility units initially and replenish daily at 00:00 up to those caps under the scheduled essential custody operating budget. No personal funds, clothing ownership or wearable inventory changes from the arcade interface. A shortage is a visible facility service condition, not a hidden source of garments.

<a id="sec-4-19-4-5"></a>
##### 4.19.4.5. Clean Sweep — janitorial and trustee work

**Objective:** Collect the assigned pieces of litter and deposit every one into the designated large garbage bin. The player remains in normal world control throughout the assignment. The janitorial anchor opens a compact briefing with assigned area, count, bin location and credit. Start reserves and identifies the actual litter objects, highlights the cleaning area on the map and shows a subtle remaining counter. The player will be able to use direct disposal or throw objects into the bin; throwing is optional and never needed for a pass. No hard deadline or accuracy failure. The session ends immediately when the last assigned object is validly disposed or upon cancellation/interruption.

| Parameter | County Jail | State Prison |
|---|---:|---:|
| Assigned objects | 5 | 10 |
| Cleaning zones | 1 | 2 |
| Total target area | 60 m² | 180 m² |
| Allowed categories | Paper, can, bottle, cup | All eight types below |
| Expected duration (active seconds) | 45 | 60–90 |
| Score streak cap | 3 | 3 |
| Large bin capacity (assigned units) | 12 | 24 |

Each facility provides navigable, permitted common-area litter anchors, reachable from normal standing or crouched movement, with a minimum spacing of 1 m and no obstructed or forbidden positions. Jail has 10 anchors; Prison has 24 (12 per zone). Choose five or ten distinct eligible anchors using the saved session seed; Prison assigns five per zone. Prioritize existing eligible unreserved litter at those anchors; instantiate only missing litter from the facility's explicit refuse-generation queue. Each new assignment may introduce at most the configured workload from institutional use events; log the source, assigned IDs and refuse sink, and reuse eligible uncollected litter before creating new pieces. No economic value is introduced. Jail uses the four categories in rotating order; Prison uses all eight categories before repeating. Every piece has a stable ID and facility ownership; no random pickup of furniture, weapons, evidence, food or arbitrary decorative assets. Litter is non-saleable and not an inventory item. Real incidental litter may be cleaned outside the assignment but earns no session credit. The original assignment IDs remain reserved; ambient NPCs cannot collect them. A failed pickup, missed throw or drop leaves the same piece recoverable. Do not spawn replacement pieces because a throw missed. If a piece becomes unreachable because of a physics fault, recover that same ID to its last valid anchor after three active seconds out of navigable bounds; do not recover merely because it is far away. A destroyed or permanently invalid assigned piece cancels the session without bonus; normal time remains served.

| Eligible prop | Mass (kg) | Max throw speed (m/s) | Pickup reach (m) |
|---|---:|---:|---:|
| Crumpled paper | 0.03 | 8 | 1.5 |
| Empty soda can | 0.05 | 10 | 1.5 |
| Plastic bottle | 0.06 | 10 | 1.5 |
| Disposable cup | 0.04 | 8 | 1.5 |
| Empty food carton | 0.08 | 8 | 1.5 |
| Food packaging | 0.03 | 8 | 1.5 |
| Small cardboard box | 0.30 | 6 | 1.5 |
| Small garbage bag | 1.50 | 4 | 1.5 |

The physical pickup rules in [§4.13.7](#sec-4-13-7) apply to every eligible piece. Walk within 1.5 m of a bin's disposal anchor and use Dispose (F / primary contextual input) to place held litter inside with a 0.45-second interruptible animation, committing at 0.30 seconds. The bin is a real container with an opening, rim, interior trigger and retention region. Default opening 0.90 × 0.65 m; rim height 1.10 m; interior depth 0.75 m. A thrown/dropped object counts only if its center crosses the opening from above, it enters the interior and remains inside for 0.35 consecutive action seconds. Rim impact or exterior contact never counts. Direct placement uses a validated internal anchor and the same disposal commit, without requiring a simulated fall. On commit, move the exact object ID into Disposed state, remove its world collision/presentation, add one unit to bin occupancy and record the disposal event. No retrieval of already disposed refuse. At session settlement/cancel, facility waste collection removes disposed IDs from the bin and records their final sink; never reset an undisposed object to a new ID. Bin capacity is checked before acceptance; reserve enough capacity for all assigned pieces and keep incidental disposal outside the reserved capacity. A full bin refuses new objects, leaving them recoverable.

| Disposal action | Base score |
|---|---:|
| Direct disposal or drop into bin | 100 |
| Successful throw at distance < 3 m | 125 |
| Successful throw at 3–<5 m | 150 |
| Successful throw at 5–8 m inclusive | 200 |
| Successful throw at >8 m | 300 |
| Missed throw | 0 |

Measure horizontal distance from authoritative release position to the bin opening center, snapshot at release. A throw is successful only if the same airborne release ID leads to a valid disposal without another pickup/throw or touching the floor/wall outside the bin; rim contact is permitted. A failed throw resets the streak when the object settles outside the bin (speed <0.15 m/s for 0.5 seconds), hits an exterior floor/wall or is picked up before disposal. Direct disposal resets the throw streak and grants 100 points. On successful throw increment streak and multiply base score by min(3, 1 + floor(streak / 3)); apply to assigned objects only. No extra score for throwing at residents, damaging objects or generating more litter. Standard collision feedback and NPC reactions apply; no projectile weapon damage or explosive behavior is added to refuse. Keep score and optional elapsed-time display unobtrusive; bin impact sounds and a short confirmation cue reward successful disposal.

<a id="sec-4-19-4-6"></a>
##### 4.19.4.6. Results, grades and records

| Grade | Tray Rush / Spin Cycle | Clean Sweep |
|---|---|---|
| S | 100% accuracy and completed count ≥ ceil(1.15 × target) | All assigned pieces disposed, score ≥ 2 × (100 × target) |
| A | ≥95% accuracy and target reached | All assigned pieces disposed, score ≥ 1.5 × (100 × target) |
| B | ≥90% accuracy and target reached | All assigned pieces disposed, score ≥ 1.2 × (100 × target) |
| C | ≥80% accuracy and target reached | All assigned pieces disposed |
| F | Below workload or accuracy requirement | Canceled/invalidated before completion (display Abandoned for voluntary cancellation) |

Use highest qualifying grade, exact integer comparisons (including ceiling), and no random score adjustment. Cleaning grades are based on optional skill, not a time limit. C through S earn exactly 60 seconds in Jail or 120 seconds in Prison, capped to outstanding time. No grade, high score, streak, assistance setting or repeat attempt modifies credit. No bonus for failure, interruption or abandonment. On release due solely to active service, record interruption separately rather than falsely marking a failure. Results display activity/facility, grade, score, evaluated accuracy or disposed count, best streak, completed/target, active seconds served, actual bonus credited, remaining sentence and personal-best indicator. Replay returns to briefing at the same station if still eligible; no compulsory retry, global leaderboard or additional unlock.

Persist separate records by resident ID, facility type, activity type, scoring configuration version and assisted flag: attempts started, completed, passes/failures, abandonments, release interruptions, best score, best grade, best streak, best passing active duration, cumulative correct trays/loads/disposals, errors, score, active seconds and bonus seconds. Compare best score on completed sessions only; ties preserve earliest achievement. Keep historical records when tuning changes; new config versions use separate bests. Statistics are private in the Character/Legal read model and do not create public reputation or an employment qualification.

<a id="sec-4-19-4-7"></a>
##### 4.19.4.7. Work session authority, persistence and settlement

CustodyWorkService owns session lifecycle, authoritative arcade action validation, score and work completion. Custody owns sentence time, credit and release. Inventory/WorldObject services own actual stock, garment and prop locations. Tasks owns background worker tasks, station/anchor reservations and activity interruptions. Economy owns facility funding and supply postings. KLASP resolves prompts; GUI submits commands and renders snapshots, never writes score, clock, sentence or inventory.

Session lifecycle: Offered (briefing, no credit) → Active (atomic reservation, immutable facility/config/seed) → Settling → Passed/Failed/Abandoned/Interrupted. Begin validates custody record and facility, authorized range, health/restraint, free player session slot, resources and unique request ID. Reserve stock/anchors and snapshot current sentence ID set, config version, active time baseline and mode. Repeated Start with the same request returns the existing session. A new attempt requires a new ID and eligible state. Preparation has no resource charge until active start. All in-session actions carry session ID, monotonically increasing command sequence and expected revision. Validate active state, eligible target/slot and time at command execution. Reject stale/duplicate commands without score or transfer. Deterministic machine/ticket updates use normal active session time; no client wall clock, UI animation timer or offline tick. Process due state transitions before new commands at the same timestamp, stable ID tie-break. Deadline is exclusive for input. Integer score operations use checked arithmetic.

Finish recomputes grade from committed outcomes and validates custody context. In one durable settlement transaction, mark terminal state, release unused reservations, finalize facility resource outcomes, post stats and, if passed, issue unique WorkCredit ID derived from session ID. Credit applies once to oldest outstanding eligible sentence obligation first (creation time then stable ID), then subsequent eligible obligations until exhausted or zero remains. Active service is separate and counted once by the custody clock; capped bonus = min(facility configured credit, total remaining). No payment or credit after transfer/escape/death invalidation before commit. If saving mid-session, persist the exact state, authoritative elapsed time, queue/order/load/prop IDs, committed actions, deadlines, random state, score/streak, reservations and last sequence. Reload reconstructs UI/animations and resumes from checkpoint without advancing timers, rerolling tickets, repeating disposal or resetting credit. Pending pickup/disposal uses the shared animation commit boundary; precommit reservations can be canceled safely, postcommit state is authoritative. An incompatible save/session restoration ends the session as Interrupted and releases resources without undoing committed work or time. A terminal session never becomes Active on reload. Persist the WorkCredit receipt and statistics in the same checkpoint as sentence mutation; a duplicate finalization returns the original receipt.

Facility configuration includes three station IDs/anchors, activity profile/version, allowed custody states, work counts, machine/ticket timing, score rules, resource references, allowed cleaning zones/litter anchors, bin IDs/capacity, NPC animation anchors and interaction labels. Missing anchors, impossible orders, insufficient baseline resource funding, inaccessible litter or invalid state transitions are invalid facility configuration. Active work remains available without a schedule; stock/service interruptions must be genuine exceptional conditions resolved by the shared facility service systems. No arbitrary difficulty scaling, hidden rewards or civilian job fallback.

<a id="sec-4-19-5"></a>
#### 4.19.5. Death during pursuit, in custody or while fugitive

At the lethal transition, capture a RecoverySnapshot before clearing contact references. **Actively pursued** means the player is the current target of an authorized Pursuing or Containment state. Searching, Investigating and Dormant alone do not qualify. A nonzero star display by itself is insufficient. If pursuit is active, recover into County Jail or State Prison using the highest qualifying incident peak in that pursuit and outstanding custody precedence. This is the selected custody recovery abstraction even if the fatal hit came from another actor. It is not an automatic legal record of an officer witnessing unrelated private crimes.

For pursuit death, apply both death and formal-arrest consequence policies ([§4.19.9](#sec-4-19-9)): separate death and arrest fees, one loss of the current Pocket Cash, death disposition of items first, then booking of surviving eligible items. Generate one linked recovery event and one formal-arrest event; retrying the transition cannot repeat either fee or transfer. Insufficient Checking deducts only available funds per configured fee; never go negative or draw Savings. Record the unpaid portion of each fee as a distinct outstanding obligation; preserve unpaid assessed fines separately. Show a combined outcome summary.

Death while already incarcerated preserves the existing facility and sentence, applies death consequences once and recovers the resident in its infirmary or a guarded medical holding state before returning to the same custody. It does not create another arrest fee merely because the resident remains in custody. Facility garments are replaced only through recorded issue/return or loss. Medical recovery does not grant sentence credit unless active custody gameplay actually runs.

A fugitive without an active pursuit recovers at the selected valid safehouse or hospital, with fugitive status, confirmed warrants and unserved sentence intact. Apply ordinary death consequences only; do not assess a recapture fee or create a new arrest without an authorized recapture. Recovery precedence is **actual incarceration or committed booking → active authorized pursuit custody → valid selected safehouse → hospital**. Outstanding sentence alone never relocates a resident. A later lawful recapture resumes the outstanding obligation.

<a id="sec-4-19-6"></a>
#### 4.19.6. Bounded high-tier enforcement

The dispatcher maintains explicit patrol, tactical and reserve rosters, response budgets and entry points. At tiers 1–3 use local inquiries, apprehension and coordinated pursuit. Tier 4 introduces one five-person Regional Tactical squad; tier 5 coordinates the Regional Tactical Team and localized restrictions; tier 6 additionally activates the Military emergency authorization and bounded allocation in [§4.19.8.5](#sec-4-19-8-5). These tiers differ in decisions, resources and search coverage, not only damage multipliers or icon count. Every arriving officer or soldier is a persistent roster resident with equipment and a dispatch assignment.

Spawn/activate reinforcements only at valid world entry points outside direct player view, then route them normally. Do not create units behind the player or replace losses infinitely. Available resources can be exhausted; the authorized response tier remains a legal/dispatch record even when fewer units can arrive. End temporary restrictions through scheduled expiry or case resolution. Preserve at least one essential recovery/service route. Paradiso demonstrates these behaviors on foot; vehicle pursuits remain later work.

<a id="sec-4-19-6-1"></a>
##### 4.19.6.1. Medical dispatch and field treatment

Hospitals employ Doctors, Nurses and EMTs through existing independent employment/qualification records. Doctors diagnose and treat serious injuries and oversee recovery; nurses provide bedside care, monitoring and supplies; EMTs respond to reported injuries and stabilize/treat living patients. Initial Paradiso minimum: one doctor, one nurse and two EMTs. Dispatch creates a linked medical call when credible incident reports mention injury or a valid later observation establishes a patient. Medical calls may exist independently of crime and use finite staff, supplies, travel and assignment availability. In pedestrian Paradiso EMTs travel on foot; future ambulance transport is not required. EMTs prioritize urgent patients and can wait until a scene is safe; police coordinate medical access without treating the patient as guilty. EMTs may treat civilians, officers, suspects and the player. A reachable consenting player can select Request Treatment through KLASP; full Health restoration costs $25 Pocket Cash, charged once when treatment completes. No stock or funds means no paid full heal; emergency stabilization may still be funded by hospital policy, without free full restoration. Full Health means current HP restored to maximum; armor, serious localized injuries, Focus, wanted state and custody are unchanged unless separately treated/authorized. NPC treatment uses funded hospital/coverage policy, never creates money. Dead patients cannot be revived by the field service. Treatment uses a world-active interruptible session, actual supply consumption and patient reservation; abort before commit costs nothing. Persist call and treatment IDs, payments, supply consumption and resulting health atomically. Hospital recovery and death fees remain distinct.

<a id="sec-4-19-7"></a>
#### 4.19.7. Offense catalog and response scenario

Use the offense names in the catalog for all legal records and displays. Each row is a distinct offense family; variants are not additional families. Initial stars are a response floor once supported by evidence, not an automatic personal identification or cumulative crime counter.

| ID / offense | Initial stars | Playable trigger and distinct elements | Initial disposition |
|---|---:|---|---|
| O01 — Larceny | 1 | Intentional unauthorized taking of another's physical property, without coercion; includes shoplifting and ordinary loot theft. | $100 fine plus restitution |
| O02 — Simple assault | 1 | Unjustified intentional unarmed attack that does not qualify as aggravated assault or homicide. | $250 fine and/or 3 jail minutes |
| O03 — Criminal mischief | 1 | Intentional unauthorized damage to another's property, including ordinary security-device damage without evidence-tampering intent. | $150 fine plus damage liability |
| O04 — Aggravated assault | 2 | Unlawful attack with a deadly weapon, or intentional serious nonfatal injury; excludes the same act classified as murder. | $500 fine, 3–6 jail minutes |
| O05 — Menacing | 2 | Intentional unlawful threat of imminent harm, including threatening with a weapon, without completed assault or coercive taking. Mere possession or ordinary aim without a qualifying threat is insufficient. | $300 fine, 3 jail minutes |
| O06 — Robbery | 2 | Taking or attempting to take property by force or threat; includes the armed register encounter. | $600 fine, restitution, 6 jail minutes |
| O07 — Murder | 2 civilian / 3 law enforcement | Unlawful intentional killing; victim status at incident time determines response variant, including Regional Tactical. | 6–10 jail minutes, damages |
| O08 — Unlawful possession of a controlled substance | 1–3 | Knowing unauthorized possession of the six configured commodities, established through valid discovery; quantity/aggravation under [§4.8.2](#sec-4-8-2). | [§4.8.2](#sec-4-8-2) fines and configured aggravated custody |
| O09 — Escape | 3 minimum | Unauthorized departure from lawful custody through the existing escape outcome. | Preserve remaining sentence; add 3 adjudicated minutes |
| O10 — Criminal trespass (New) | 1 | Knowingly entering or remaining in a restricted zone after clear notice, without permission; ordinary access errors or valid invitations do not qualify. | $100 fine or warning |
| O11 — Burglary (New) | 2 | Unauthorized entry to a building with independently established intent to commit theft or another qualifying crime there; replaces trespass for that entry. | $400 fine, 3–6 jail minutes |
| O12 — Receiving stolen property (New) | 1 | Knowingly accepting or retaining property stolen by another resident; provenance alone does not establish knowledge, and the original thief is excluded for that taking. | $200 fine, return or evidence custody |
| O13 — Bribery (New) | 2 | Explicit offer or acceptance of value in exchange for improper exercise of public authority; ordinary restaurant tips and lawful fees excluded. | $500 fine, 3 jail minutes |
| O14 — Impersonating a public servant (New) | 2 | Knowingly claiming police authority without a valid entitlement, through a designated false-authority interaction; wearing a uniform alone is not sufficient. | $400 fine, 3 jail minutes |
| O15 — Tampering with evidence (New) | 2 | Intentional unauthorized interference with a case-relevant item or record to impair its availability as evidence; routine authorized deletion excluded. | $500 fine, 3–6 jail minutes |
| O16 — Obstruction of justice (New) | 1 | Intentional material interference with a lawful investigation or custody task through a designated interference action; mere proximity, silence or walking away from voluntary questioning excluded. | $200 fine, 3 jail minutes if the act results in a formal booking; otherwise fine only |
| O17 — False imprisonment (New) | 2 | Intentionally restraining or confining another resident without consent or valid authority; excludes lawful custody and ordinary contact animations. | $500 fine, 6 jail minutes |
| O18 — Embezzlement (New) | 2 | Intentional conversion of funds or goods entrusted to the actor under a business, employment or treasury agreement; distinct from taking property never entrusted to the actor. | $500 fine, restitution, 3–6 jail minutes |
| O19 — Unlawful distribution of a controlled substance (New) | 2–3 | Committed unauthorized commodity sale or transfer under [§4.8](#sec-4-8); mere possession and unaccepted offers excluded. | [§4.8.2](#sec-4-8-2) fines plus configured 3–6 jail minutes |

**Non-overlap and adjudication:** Classify the same conduct into the most specific supported family, not every matching description. Murder supersedes assault for the same victim/action; robbery supersedes its constituent taking and threat; burglary supersedes trespass for the same entry; embezzlement supersedes larceny for the same conversion; evidence tampering supersedes criminal mischief or generic obstruction for the same interference; distribution supersedes possession of the same transferred units in that transaction. Separately established acts or victims can produce distinct charges, with existing booking caps and restitution deduplication. An independently completed theft after burglary may be separate; entry and taking are different acts. No automatic charge for a rejected transaction, accidental collision, failed permission check or mere suspicion. Intent is determined through authored action semantics, consent, authority and evidence, not arbitrary inference from player movement. Lawful defense and justified force do not generate assault/murder charges. A fatal outcome updates the existing act and victim record, not a duplicate assault penalty.

**Playable implementation:** O10–O19 are required now. Reuse zone/access events, physical asset provenance and explicit knowledge acknowledgments, KLASP conversation options, case-linked security records, existing restraint sessions, business ledgers and commodity transactions. Add bounded interaction intents for unauthorized entry, accepting known stolen goods, improper payment, false authority, case interference, unauthorized restraint and entrusted-asset conversion where existing capabilities do not already expose them. These actions use explicit consent and authority checks with observable outcomes. Burglary intent must be established by a committed authored objective or other explicit gameplay evidence; entering a building alone is never sufficient. Unauthorized restraint uses an actual interruptible restraint state with release and NPC refusal/reaction, never an invisible permanent lock. Each new family must have a playable positive scenario and a lawful/negative control. NPCs use the same resolver as the player.

**Escalation is not a crime:** Four, five and six stars are operational emergency authorizations, not offense names. Tier 4 requires substantiated continuing severe danger beyond ordinary response capacity; tier 5 requires new credible severe-emergency evidence after tier 4; tier 6 requires new credible evidence of ongoing maximum emergency after tier 5. No automatic timer, kill counter or resource depletion escalates a case. Initial custody durations for qualifying incidents at those peaks remain 10/15/20 prison minutes. Existing peak-tier routing preserves County Jail for two-star civilian murder and three-star officer murder unless a separate qualifying higher peak or outstanding prison obligation applies. Fleeing alone is not a new offense. Stars never authorize force by themselves.

**Data contract:** OffenseDefinition stores stable family ID, variant, elements, exclusions, initial response floor, evidence requirements, disposition and supersession rules. OffenseAct stores event ID, actor/victim/property IDs, timestamp, private intent/context, observation links, classification revision and adjudication state. Resolve from committed gameplay events, separate private facts from acquired evidence, and update charges atomically. Persist classification and migration version; historical finalized dispositions are not silently recalculated. Existing unresolved records migrate only where their recorded elements support a new family; ambiguous legacy records retain their original liability and are flagged for review. Fine values outside the existing approved schedule are working balance defaults.

<a id="sec-4-19-8"></a>
#### 4.19.8. Response behavior and command simulation

<a id="sec-4-19-8-1"></a>
##### 4.19.8.1. Station roster and organization

> **Review note:** Design query: eight tactical-qualified officers plus one dual-role commander is described below, but the same paragraph also calls the full team eight-person. See [§4.19.1](#sec-4-19-1) and the records in [§6.3.2](#sec-6-3-2). Confirm whether the commander is included in the eight.

City police departments are varied by county, not copies of one template. Paradise City has the largest department. Authorized sworn totals are: Paradise City 16, Scab City 12, Rockmore 9, Suerte 7 = 44 city police island-wide. Each department has one Chief of Police. The table below is the full authorized roster for each department; no department may exceed its total. These labels are special duty assignments/qualifications on the existing membership record, not a resurrection of exclusive global Roles or additional joinable factions. Rank remains Cadet → Officer → Sergeant → Lieutenant → Chief of Police. The smallest department, Suerte, has no Lieutenant post: a real small agency does not carry a middle-management rank it cannot staff, and its Chief supervises through its Sergeant. Tactical assignment does not automatically grant rank, promotion or command outside its team. The chief is a real resident and remains counted even when unavailable. Player appointment fills a roster post via vacancy/succession, never creates an officer beyond that department’s authorized total. Injured, deceased, off-duty or detained staff remain recorded; vacancies are filled through recruitment, not invisible instant replacements. Paradise City Police Department serves the four Tropica districts alongside the separate five-person Tropica Sheriff’s Office. Agency and county IDs are mandatory. Each future commissioned city receives its own department under its own row in this table, not a copy of Paradise City’s roster.

| City Police Department | Chief | Lieutenant | Sergeant | Officer | Cadet | Total sworn |
|---|---|---|---|---|---|---|
| Paradise City | 1 | 1 | 3 | 8 | 3 | 16 |
| Scab City | 1 | 1 | 2 | 6 | 2 | 12 |
| Rockmore | 1 | 1 | 1 | 4 | 2 | 9 |
| Suerte | 1 | 0 | 1 | 4 | 1 | 7 |
| Total city police | 4 | 3 | 7 | 22 | 8 | 44 |

| County Sheriff’s Office | Sheriff | Undersheriff | Deputies | Total | Pursuit cap | Retained for essential services |
|---|---|---|---|---|---|---|
| Tropica | 1 | 1 | 3 | 5 | 3 | 2 |
| Chabola | 1 | 1 | 2 | 4 | 3 | 1 |
| Rocosa | 1 | 1 | 1 | 3 | 2 | 1 |
| Paramo | 1 | 1 | 1 | 3 | 2 | 1 |
| Total sheriff | 4 | 4 | 7 | 15 | — | — |

**Staffing rationale.** Agency sizes follow continuous coverage requirements rather than population ratios. Staffing must support desks, patrols, supervision, custody, leave and concurrent calls. Paradise City (16), Scab City (12), Rockmore (9) and Suerte (7) have distinct department sizes. Each sheriff office has a Sheriff, an Undersheriff and one to three Deputies. Specialist coverage is shared through the island Regional Tactical Team.

**Span of control.** Supervised personnel per Sergeant (Officers + Cadets ÷ Sergeants) are: Paradise City 11 ÷ 3 = 3.7, Scab City 8 ÷ 2 = 4.0, Rockmore 6 ÷ 1 = 6.0, Suerte 5 ÷ 1 = 5.0. All sit at or below the common 1:5–1:7 supervisor span used as an upper bound; the larger departments supervise more tightly because they can, the smaller departments sit at the bound because they have only one Sergeant. Suerte’s missing Lieutenant is deliberate: its Chief supervises through its single Sergeant rather than carrying a middle-management rank the department cannot staff.

**Regional Tactical Team (no separate SWAT headcount).** Real small departments do not each maintain a full-time SWAT team; they form a regional team from officers across agencies. Paradiso does the same. The island Regional Tactical Team is eight dual-role tactical-qualified officers drawn from the city rosters — Paradise City three, Scab City two, Rockmore two, Suerte one — plus one Tactical Commander, a dual-role assignment held by the Paradise City Lieutenant, not an extra post. The team deploys as one five-person squad (Tactical Commander + four Tactical Officers) for a single incident. The full eight-person team deploys only for a Tier 6 island emergency when authorized. No city has its own SWAT team, no tactical post is counted twice, and losing a tactical-qualified officer reduces both that home department’s regular strength and the tactical pool.

| Position | Gameplay responsibilities |
|---|---|
| Cadet | Supervised patrol support, public desk and training; no independent arrest authority. |
| Officer | Patrol, respond, investigate, aid, lawful apprehension and reports. |
| Sergeant | Supervises assigned officers, checks grounds, manages scene tasks and handoffs. |
| Lieutenant | Prioritizes competing calls, approves extraordinary response within authority and coordinates teams. |
| Chief of Police | Department policy, staffing, budgets, succession and authorized strategic oversight; not a routine responder. |
| SWAT / Regional Tactical | Island Regional Tactical Team assignment, higher training and issued protective equipment; same perception and force rules. |
| SWATCOMMANDER / Tactical Commander | Coordinates the assigned five-person Regional Tactical squad’s objectives, readiness, safety and withdrawal; reports to authorized station command. |

**Department operating budget:** Each department’s authorized roster in [§4.19.8.1](#sec-4-19-8-1) and its readiness/response contracts remain mandatory. Payroll, procurement, supplies and discretionary assignments consume the funded departmental budget under [§4.6.5](#sec-4-6-5). Chief authority is limited to allocated purposes, available funds and required approvals. Funding pressure changes discretionary activity, not lawful grounds, mandatory staffing/response floors or essential emergency coverage. Persistent officers use the same off-duty schedules, needs and economic rules as other residents.

<a id="sec-4-19-8-1-1"></a>
###### 4.19.8.1.1. County Sheriff offices and city jurisdiction

Each commissioned county has a separate county station/Sheriff's Office with varied authorized personnel: Tropica five (one Sheriff, one Undersheriff, three Deputies), Chabola four (one Sheriff, one Undersheriff, two Deputies), Rocosa three (one Sheriff, one Undersheriff, one Deputy) and Paramo three (one Sheriff, one Undersheriff, one Deputy) = 15 sheriff personnel island-wide. These are agency office/duty labels on the existing Law Enforcement membership, with Sheriff mapped to tier 5, Undersheriff tier 4 and Deputy tier 2 unless separately promoted into a configured supervisory post. Tropica therefore has 21 authorized Law Enforcement posts (16 city + five sheriff); four fully commissioned counties have 59 (44 city + 15 sheriff), all counted within the 500-person island capacity. Sharing a facility shell never shares an occupant or duplicates a weapon. Sheriff and city chief are distinct offices, neither an extra formal faction nor a sixth rank.

The county Sheriff personally joins a valid five- or six-star pursuit when living, qualified, available and not the suspect. The Undersheriff assumes incident command if necessary; absence never teleports, resurrects or grants immunity to the Sheriff. At lower stars the office performs county administration, lawful warrant processing, custody coordination and independently authorized non-pursuit assistance; no Sheriff pursuit allocation before five stars. Routine city policing remains the city department's responsibility. A serious NPC offender triggers the same Sheriff rule as the player.

Maximum county pursuit commitment is the county sheriff cap across all active county five/six-star incidents combined: Tropica three, Chabola three, Rocosa two, Paramo two. Retain two personnel for essential county services when the office has five posts (Tropica); otherwise retain one. With N living occupied posts, cap = N − retained, further reduced by qualifications, injuries and prior reservations. The Undersheriff can deploy as acting commander only with a valid essential-service handoff. No county-specific SWAT team is generated; tactical response is the island Regional Tactical Team. City incident ceilings remain those in [§4.19.8.2](#sec-4-19-8-2). Across all commissioned city and sheriff agencies, the island active pursuit budget is 28 Law Enforcement personnel, plus the existing separate 35 Military ceiling; this is a dispatch ceiling, not a guaranteed spawn count. Reserve essential services first and prioritize incidents; high legal tier is retained during a staffing shortfall. No per-county multiplication of Military support.

One logical island Dispatch coordinates agency-owned units and case-scoped objectives. At five-plus stars county command coordinates the joint incident; city officers retain their qualifications and chain of responsibility. Border crossing requests a receiving-agency handoff and shares only authorized observations/warrants with lineage. The source agency retains responsibility until acceptance; records use the same case/offense IDs, with one set of liabilities and historical peak. Stars, outstanding fines, sentence and identification confidence do not reset or stack at a border. Sheriff's involvement is an escalation of response, not new proof or automatic force authorization. On reduction below five stars, stop new Sheriff pursuit assignments and finish safe handoff/recall; distinct lawful non-pursuit duties may continue.

Office appointment requires the player or NPC to satisfy the common five-tier Law Enforcement gates and the office's qualified vacancy/authorization. Sheriff is an alternate tier-5 office to city Chief, not a simultaneous extra executive entitlement. One resident cannot hold both exclusive posts. The player's authored leadership mission can resolve a lawful Sheriff appointment with county approval; NPC succession uses equivalent recorded achievements. No general Sheriff election simulator or separate career ladder is required.

Gross standard-shift pay is $240 per Deputy, $320 Undersheriff and $400 Sheriff. Per normal shift: Tropica (five personnel) $1,440 gross, $85 tax and $1,355 net (three Deputies $42 tax, Undersheriff $19, Sheriff $24); Chabola (four personnel) $1,200 gross, $71 tax and $1,129 net; Rocosa (three personnel) $960 gross, $57 tax and $903 net; Paramo (three personnel) $960 gross, $57 tax and $903 net. Island sheriff total per routine shift is $4,560 gross, $270 tax and $4,290 net. Budget the same maximum three authorized shifts/segments per day as other public services: per-county Sheriff payroll ceilings before supplies are Tropica $4,320, Chabola $3,600, Rocosa $2,880 and Paramo $2,880. Fund one routine shift each; extra work requires earned emergency segments and fatigue-safe scheduling. Qualified residents fill posts before funded external arrivals, through actual departures/arrival capacity. Replenishment is never an instant combat replacement.

The 70% police share of local tax includes city and county law services. Allocate its whole-dollar total among commissioned agencies proportionally to approved daily essential costs, using largest remainders and stable agency IDs; the remaining 30% remains civic. Outside appropriations and the protected three-day essential reserve include sheriff payroll, equipment and all commissioned facilities. County activation requires a prospective budget revision and funded roster, not four copies of existing money. Fines and legal fees still pay the government collection account, never personal Sheriff accounts or pursuit commissions.

<a id="sec-4-19-8-2"></a>
##### 4.19.8.2. Wanted response profiles

| Stars | Initial allocation ceiling per incident, per department (city personnel, including any Regional Tactical squad members deployed) | Game behavior |
|---|---|---|
| 0 | No incident allocation | Routine patrol, desk, training and breaks. |
| 1 | 1–2 regular personnel (any department) | Assess reports, speak with witnesses, request cooperation, warn/cite or arrest where justified. |
| 2 | 2–3 regular personnel (any department) | Active apprehension, verbal commands, assistance requests, medical referral and evidence follow-up. |
| 3 | Paradise City 4–5; Scab City 3–4; Rockmore 2–3; Suerte 2 | Supervisor-led coordination, broader search objectives, scene management and custody handoff; Regional Tactical remains on standby. |
| 4 | Paradise City up to 8; Scab City up to 6; Rockmore up to 5; Suerte up to 4; each including at most one five-person Regional Tactical squad when authorized | Specialized response to a substantiated severe emergency; regular officers manage public safety, evidence and medical coordination. |
| 5 | Paradise City up to 10; Scab City up to 8; Rockmore up to 6; Suerte up to 5; each including at most one five-person Regional Tactical squad; plus shared county Sheriff cap (Tropica 3, Chabola 3, Rocosa 2, Paramo 2) | County Sheriff joins pursuit/command with available deputies, coordinated objectives and lawful restrictions. |
| 6 | Paradise City up to 12; Scab City up to 9; Rockmore up to 7; Suerte up to 5; each including Regional Tactical personnel; plus shared county Sheriff cap; island Military cap 35 | Sheriff response continues; authorized Military support retains 15 personnel at full strength ([§4.19.8.5](#sec-4-19-8-5)). |

These ceilings are game tuning, not mandatory deployments. Chief remains outside police response counts. Military personnel are counted separately, with an island-wide rather than per-incident ceiling. Cadets count toward regular ceilings but require supervision. Regional Tactical squad members are counted inside their home department’s ceiling, not added to it. A station can exhaust its resources; competing incidents, injuries, shifts and custody duties reduce available allocation. Never duplicate a team or spawn unlimited substitutes. Essential public desk, custody and medical services retain a functional fallback: Paradise City retains at least three regular personnel, Scab City at least two, Rockmore at least one and Suerte at least one outside any single incident. Tropica implements city, sheriff and island Military coordination with separate finite rosters and no required vehicles. Later counties add their own commissioned agencies within the same island population and dispatch limits.

<a id="sec-4-19-8-3"></a>
##### 4.19.8.3. AI behavior contracts

Use shared NPC task and combat systems with department-specific policy, personality and training parameters. Dispatch allocates incident goals, supervisors allocate tasks, and individual NPCs select actions from permitted capabilities. Regular police emphasize public contact, investigation, arrest, witness assistance, report writing and disengagement when injured or exhausted. Regional Tactical emphasizes team cohesion, protected movement animations, disciplined communication, threat assessment and coordinated resolution of high-risk game encounters. Use abstract authored encounter objectives (protect civilians, contain incident, assist teammate, request surrender, resolve threat, secure scene) rather than simulating real tactical procedures. Both types can use existing cover, defensive movement and restraint systems; neither has privileged knowledge or automatic lethal force. SWAT feels distinct through equipment, animation, confidence, reliability, communication and coordinated task completion, not inflated health or supernatural accuracy.

Officer lifecycle: available → assigned → traveling → assessing → investigating/engaging → handoff → report/restock → available. Interruptions include injury, loss of contact, surrender, conflicting emergency, unavailable navigation and supervisor cancellation. Individual fitness, experience, fatigue, stress and confidence affect running endurance, willingness to continue and task quality. Use bounded communication delays and information provenance; other officers receive observations, not exact hidden target transforms. A surrender request must have a visible/audible prompt and a reasonable response window; committed surrender lowers threat evaluation, blocks incompatible player attacks and enables valid custody actions. Renewed threatening conduct re-evaluates state. A wounded or compliant resident is not automatically an active threat. Medical emergencies may interrupt nonessential tasks. No arbitrary force merely because stars are high.

Dispatch records: stationId, departmentId, incidentId, responseTier, assignedResidentIds, teamId, objective, authorization, known observation refs, status, start/expiry and revision. Team readiness derives from actual member availability and equipment. De-escalation releases assignments and preserves case evidence, outstanding warrants and incident peak. Show understandable radio/subtitle feedback, visible arrival/departure, role-distinct animation and uniform cues; no hidden tactical positions on the player HUD. Use simulation-time decisions, deterministic tie-breaking and event-driven invalidation.

<a id="sec-4-19-8-4"></a>
##### 4.19.8.4. Observable officer intelligence and encounter choreography

The player should recognize a coordinated institution through visible behavior, not through debug statistics. Use a shared goal/task planner with distinct personal animation states, an interruptible decision loop and bounded authored encounter beats. The planner chooses among authorized investigation, public assistance, communication, apprehension, medical handoff, defensive combat and recovery objectives; it never reads private target coordinates. Coordination uses shared objective assignments and acknowledgment.

| Situation | What the player sees/hears | Required simulation behavior |
|---|---|---|
| Ordinary patrol | Officers walking beats, chatting, checking a phone/radio, helping residents, resting at station | Actual schedules and interruptions; no permanent combat stance |
| First report | An officer pauses, acknowledges radio, changes pace and heads to the incident | Assignment and travel use actual navigation; no instant appearance |
| Uncertain identity | Officer looks between witnesses and nearby residents, asks questions and checks reported description | Confidence and evidence gates; innocent NPCs can be cleared |
| Lawful contact | Officer addresses player with a clear request; KLASP offers context-appropriate Talk, Comply or Surrender | Voluntary contact distinct from detention; requests have a response window |
| Apprehension | Officer signals for assistance, draws equipment only when justified, acknowledges compliance and performs restraint animation | Valid grounds, threat assessment and participant reservation; no teleport or instant arrest |
| Active dangerous encounter | Officers visibly react to impacts, use existing protective animations, communicate and assist injured colleagues | Existing combat resources, damage and authorized goals; no precision or health cheats |
| Lost contact | Running transitions to searching; officers look around, exchange updates and eventually return to ordinary duties | Search objective budget, last acquired observation, no tracking through walls |
| Regional Tactical arrival | Distinct uniforms, deliberate movement, commander acknowledgment and team-level objective feedback | Actual five-person Regional Tactical squad roster, coordinated task ownership and readiness, no duplicate assignments |
| Surrender or injury | Officers lower or redirect weapons as appropriate, call for aid, allow treatment and transition to custody or release | Reassess immediate threat; medical dispatch independent of guilt |
| Scene conclusion | Officers interview remaining witnesses, collect actual evidence, remove temporary restrictions and depart | Case/task completion, evidence custody, report and restock persist |

**Coordination and variation:** Every incident has one accountable coordinator; every task has a unique owner or declared shared objective. Officers acknowledge or decline assignments with reason codes. When a resident becomes unavailable, reassign the unfinished objective rather than reset it. A supervisor can change priorities as evidence or patient needs change; other NPCs finish or cancel their current animation safely before accepting a replacement objective. Avoid identical simultaneous voice lines, gestures and movement starts. Regular officers differ in endurance, stress, experience and judgment; SWAT has more consistent training, equipment readiness and team acknowledgment, not immunity to fatigue or mistakes. Both use the shared Personality System ([§4.10](#sec-4-10)); trained bravery and tactical profiles affect eligible choices without overriding mandatory staffing, independent legal grounds or actual equipment. Show exhaustion through breath, slower movement and recovery rather than hidden arbitrary pursuit termination. Use existing navigation reservations to avoid crowding, with authored fallback animations when paths fail. Keep coordination within the shared objective and navigation systems.

**Player-facing response rhythm:** At one star, prioritize visible conversation, assessment and warnings where lawful. At two stars, emphasize clear apprehension requests and assistance. At three stars, show supervisory coordination and multiple distinct scene responsibilities. At four stars, introduce a recognizable specialized team and more visible public-safety support. At five and six, expand simultaneous objectives, medical workload, service disruption and command presence within the finite roster. A high-tier scene with a compliant suspect can resolve peacefully; a low-tier scene with credible immediate danger can require protective action without falsely increasing charges. The player must be able to distinguish an officer searching from one who has recognized them, through body language, speech and the existing HUD phase, without revealing private evidence.

**Presentation and KLASP:** Direct interaction remains F. Hold RMB for social focus; expose only authorized contextual actions and show unavailable reasons when appropriate. Use the existing surrender binding and input arbitration; no second arrest UI. Officers visibly holster, draw, reload, speak, acknowledge, restrain, provide aid and return to routine with valid equipment and animation transitions. Subtitle important commands, provide non-audio equivalents and avoid overlapping critical dialogue. Camera remains player-controlled outside existing authorized interaction sessions. No uninterruptible arrest cutscene before a valid restraint commit.

**Runtime and debugging:** Record assignment ID, objective state, observed fact references, authority, stress/fatigue, animation state, communication acknowledgment and reason for transition. Use existing perception and task budgets; refresh immediately on important events such as surrender, injury or new reports. Debug views may expose planner state to developers only. Persist committed assignments and case facts; rebuild transient animation/navigation handles on load. Offscreen execution consumes actual time and resources, with no invented observations. Verify behavior using recorded encounter traces and manual playtests, not only star counters.

<a id="sec-4-19-8-4-1"></a>
###### 4.19.8.4.1. Patrol scheduling, investigations and temporary perimeters

Patrol Manager manages each department’s regular sworn personnel excluding its Chief, with per-department normal duty targets: Paradise City (15 regular) eight patrol, three station, four reserve; Scab City (11 regular) six patrol, two station, three reserve; Rockmore (eight regular) four patrol, two station, two reserve; Suerte (six regular) three patrol, one station, two reserve. Targets are not extra personnel or compulsory on-duty states. Reevaluate at dispatch events and once per world hour, assign eligible available residents by qualification, actual needs/schedules, travel and stable ID ties; preserve cadet supervision and station/custody fallback. At normal readiness Paradise City uses four paired patrol objectives, Scab City three paired objectives, Rockmore two paired objectives and Suerte one paired objective plus one supervised solo objective. If assignments cannot be staffed, record the shortfall; no generated cops or duplicated residents. Patrol objectives are authored map-zone tags and valid navigation paths, not Paradiso coordinates. Patrol observes, assists, interacts and reports; off-duty residents retain their ordinary life. Urgent alarm report creates a high-priority dispatch event; available assigned officer acknowledges and switches to a visible run when physically able, travels by navigation to reported incident and reassesses. If unavailable or path fails, record cause and reassign/defer; no teleport or private suspect tracking. On resolution return to scheduled duty, restock and rest as needed.

Investigation task graph: report accepted → scene assessment → eligible witness interviews and evidence review → candidate evaluation → lawful resolution or active search → conclusion. Each node has owner, evidence/authority references, required action, time budget, interruption reason and committed result. Default scheduling review 1 Hz and perception 10 Hz as existing; evidence collection requires real source and accessible interaction; offscreen equivalent consumes time and resources. Witness interviews use personality, knowledge and communication; contradictory reports can clear candidates. Officers investigate NPC crimes too. Scene and investigation perimeters use the existing five perimeter types, registered map geometry, actual assigned personnel and visible game-world restriction markers. Mark a perimeter proposed, active, partial, expired or released; partial coverage is explicitly reported when roster/path resources are missing. It must not imply a fully sealed area. Access changes require existing lawful authority and expiry. On completion/expiration, release scene assets and assignments, reconcile ongoing investigations and restore public access. No automatic detection inside a perimeter. Use only acquired case observations, never player transform, inventory or private relationship graph. Record replayable task traces and coverage/expiry transitions.

<a id="sec-4-19-8-4-2"></a>
###### 4.19.8.4.2. Regional Tactical building encounter objectives and gas effects

Keep one persistent island Regional Tactical Team. A substantiated high-risk incident at four stars or above may authorize a building encounter if case evidence justifies it, the building is accessible through the game’s legal permissions, and qualified team personnel are available. Use fictional authored building objective markers, shared team task reservations and coordinated preparation/stack-up animations. A sweep is an abstract sequence of room-objective interactions and visible search animations; each room state is unknown, assigned, investigated or unavailable, with completion based on actual in-game observation, not hidden occupancy. No scripted omniscience or automatic guilt for occupants. Interrupted, blocked or invalid objectives become unavailable or are reassigned; the team can withdraw. Recognize surrender, innocent occupants and injury, use existing lawful force and medical systems. Team commander acknowledges objective state and hands off completed case results to law. No separate tactical AI engine or real-world procedure is required.

Gas is a fictional finite issued Regional Tactical consumable, usable only through an authorized high-risk encounter objective; default two per five-person Regional Tactical squad, sourced from actual funded stock. Commit consumes one canonical item, creates an abstract room-scoped environmental effect with stable ID, visible non-photoreal haze, sound and accessibility warning. Initial game-balance defaults: 10 active action seconds effect, affected occupants receive a temporary coughing animation, 20% stamina recovery reduction and 15% visual-effect intensity impairment; compatible issued protective mask reduces these modifiers by 75%. No damage, automatic identification, reveal of concealed residents or effect through unrelated room geometry. Resolve from registered effect-volume membership and the shared status system, not a simulation of real-world dispersal. No stacking; refresh duration using strongest modifier. End on expiry and clear transient effects; preserve committed stock expenditure, injuries and case outcomes. The authorization gates apply to player-issued official tasks too; unsupported or interrupted use consumes nothing before commit. Cancel/reassign when tier falls, lawful grounds end, civilians require aid, or equipment is unavailable. No generated gas or extra officers. Test fictional choreography, resource accounting, room-state updates, protection and accessibility without specifying real-world entry or gas-use tactics.

<a id="sec-4-19-8-5"></a>
##### 4.19.8.5. Military emergency authorization and bounded deployment

A valid six-star escalation creates an EmergencyAuthorization linked to the case/incident and its corroborated evidence, issued under standing Government emergency policy. The President approves standing policy and resource priorities, not individual guilt or arbitrary star changes. Authorization is automatic on a lawful six-star escalation, including when the President is absent, the player holds office or the executive is suspended. The acting executive and General receive the event; no manual approval gate can block mandatory response. At stars 0–5 no Military pursuit allocation is allowed. Ordinary Military emergency assistance remains a separately authorized non-pursuit task. The existing police dispatch and criminal justice system remain accountable for investigation, warrants, booking, sentence and evidence. Soldiers assist under incident authorization; any apprehended person is transferred to a qualified police officer for lawful custody. No Military court, separate wanted meter or separate criminal penalty. Stars alone do not authorize force. Use the existing perception, recognition, permitted-action, surrender, injury, medical and safe disengagement rules.

**Allocation:** Maximum 35 distinct Military personnel across all active six-star incidents island-wide, not 35 per incident. At full strength retain at least 15 occupied personnel for command, essential base functions and routine readiness; preserve this 15-person reserve when fewer than 50 posts are occupied wherever possible. With N occupied living posts and R eligible, available personnel after essential-duty reservations, new emergency assignments may bring total committed Military emergency allocation to at most min(35, max(0, N−15), R plus already valid emergency assignments). At full readiness and 50 occupied posts this permits 35. At 40 occupied posts the maximum is 25; at 15 or fewer no new Military deployment is possible. Injury or competing assignments reduce availability further. A depleted roster does not lower the recorded legal tier or invent personnel; police continue the valid response. A full-strength reserve may contain unavailable personnel; do not count them as ready or assign them another duty. Keep General or authorized acting command and essential base tasks assigned before allocating support. Reconcile existing assignments after casualties or readiness changes at the next safe task boundary; release excess without teleportation. Allocation uses the shared dispatcher, current availability and stable resident IDs, and is separate from player direct-order UI caps. No duplicate unit, instantaneous combat replacement or additional roster creation.

**Lifecycle:** Authorization transitions issued → active → recall → closed. Revalidate incident tier, scope, roster availability and lawful grounds at assignment and continuation. When six-star authorization ends, cancel new Military pursuit tasks, finish safe handoff/recovery and return personnel to ordinary duties; retain any medical/other independently authorized work. Record costs, injuries, deaths and actual equipment state. A soldier killed in an incident remains dead, leaving a vacancy for the next Sunday intake or legitimate earlier enlistment. Do not lower the five-star police response or change the existing tier-6 State Prison route and 20-minute initial sentence. The player will be able to participate as an eligible on-duty Military member only through a valid assignment; if they become the supported suspect, suspend their conflicting duty, exclude them from emergency allocation, revoke scoped command and use ordinary case/discipline/custody rules. Neither President nor General rank provides immunity. Known public emergency notices and duty interfaces report authorization, assigned and retained headcounts, and recall; do not reveal hidden suspect locations or private evidence. Persist authorization, allocation, task ownership and recall events across streaming, pause and load.

<a id="sec-4-19-9"></a>
#### 4.19.9. Death and Arrest Consequences

| Item/state | Ordinary death | Formal arrest | Death during active pursuit / fugitive recapture |
|---|---|---|---|
| Pocket Cash | All carried currency lots lost once | Entire current balance lost once | Entire current balance lost once across the combined event |
| Checking | Death fee paid up to available balance; shortfall persists | Arrest fee paid up to available balance; shortfall persists | Both separate fees, each once |
| Savings | Unaffected | Unaffected | Unaffected |
| Owned carried firearms | Return to registered locker unless already evidence | Secure/return through locker unless evidence | Death disposition first; do not seize a second copy during booking |
| Unowned/picked-up firearms | Lost | Evidence/forfeiture under grounds | Lost once before booking |
| Carried bags and their contents | Lost; record contained items once | Secure legitimate items; seize illegal/evidentiary items | Lost once before booking; do not create matching evidence copies |
| Loose carried contraband | Lost | Evidence/forfeiture under booking rules | Lost once before booking |
| Other legitimate carried items (including phones under [§4.15](#sec-4-15)) | Retained unless in a lost bag | Personal custody container unless authorized evidence seizure | Survive death, then enter personal custody or authorized evidence storage |
| Property and stored possessions | Persist | Persist unless separately authorized seizure | Same |
| Clothing, grooming and tattoos | Equipped garments persist under item rules; body attributes persist | Garments stored and facility uniform issued | Apply death survival, then booking equipment change |
| Identity, relationships and memberships | Persist; consequences can affect agreements | Persist; suspension/dismissal evaluated separately | Same |
| Cases, warrants, Heat, notoriety and sentences | No automatic clearance | Update only through valid legal outcomes | Preserve and process custody snapshot |

Initial fees remain $100 death and $150 formal arrest. A combined event attempts $100 first, then $150, bounded by available Checking; each unpaid portion persists as a distinct fee obligation under [§4.6.6](#sec-4-6-6), payable explicitly from Checking. Assessed fines remain separate obligations. Cash loss is a physical currency disposition, not a scalar deduction; cash loss and item losses use stable event IDs and explicit sink/forfeiture records. There is no player recovery path for permanently lost cash. An item can undergo only one terminal disposition in an event.

Ordinary death uses the selected valid safehouse or hospital. Active pursuit or actual incarceration overrides that choice; fugitive status alone does not under [§4.19.5](#sec-4-19-5). Recovery restores a playable health state; initial default is full health and cleared lethal injury state after the represented treatment. Surviving armor retains its actual post-damage condition; recovery adds no armor protection or repairs. Do not grant new ammunition, Focus charge, money or equipment. Persist nonmedical consequences and apply a short safe placement transition rather than spawning inside hostile collision. Recovery never clears a confirmed case or an outstanding obligation; terminal unidentified closure follows [§4.19.1](#sec-4-19-1) independently.

NPCs do not use the player's respawn policy. Nonprotected NPCs may die persistently; ownership, relationships, jobs, crew tasks and succession update once. Major story characters use explicit protection/recovery policy ([§4.9](#sec-4-9)), not a silently duplicated replacement. Treatment consumes clinic supplies; qualified medics and the player use the same treatment validation. Downed NPCs can be helped without joining an organization.

<a id="sec-4-19-9-1"></a>
##### 4.19.9.1. Mandatory player death presentation

Only a committed lethal damage event initiates death; nonlethal arrest continues to use ordinary restraint and booking. On lethal transition, capture the recovery snapshot and disable player locomotion/actions, show physical ragdoll, then freeze the presentation and transition to monochrome, display DEAD, and only then load the committed recovery destination. Initial presentation defaults: 1.25 presentation seconds ragdoll, 0.5 seconds freeze/monochrome transition, 1.5 seconds DEAD. These are presentation time, not custody service or accelerated economic time; suspend active player simulation during the freeze/splash per time service. Reduced-motion mode uses a stable fade and text; never omit the actual lethal event. Save/reload during presentation resumes the committed event without reapplying losses, fees or arrest. Officers may lawfully apprehend a living surrendering resident without death; a lethal encounter must not teleport a living character directly to custody. No extra damage, invulnerability exploit or duplicate body is created by the camera.

<a id="sec-4-19-10"></a>
#### 4.19.10. Wanted and Heat Engineering Integration

Implement a shared law service with distinct incident, report/evidence, recognition, dispatch, perimeter, investigation, response and Heat controllers. Publish scoped committed events such as CrimeObserved, ReportReceived, EvidenceCollected, EvidenceCorroborated, CandidateCleared, SuspectRecognized, ContactLost, ResponseTierChanged, PhaseChanged, PerimeterChanged, TaskCompleted and HeatChanged. Consumers use stable IDs, revision checks and idempotency. Only the legal resolver can authorize warrants, assessed obligations or booking; HUD and awareness listeners cannot mutate them. Never subscribe officer AI to private player transforms, inventory or relationship state as a substitute for observation.

Use spatial filtering, batched perception, cached observable signatures, time-sliced AI and event-driven dispatch. Nearby agents execute full tasks; unloaded regions use bounded scheduled abstractions that preserve provenance, resources and outcomes. Initial scheduling defaults: nearby perception 10 Hz, dispatch on events plus 1 Hz review, regional Heat periodic or event-driven; profile against the engine budget before adopting. Persist investigation/dispatch/perimeter revisions and expiration clock semantics; rebuild transient actor references from stable IDs. No global per-frame officer-by-suspect scan.

Provide developer inspectors for evidence lineage, recognition reasoning, phase/tier transitions, perimeter geometry, unit allocation, task progression and knowledge-access violations. Record synthetic/replayable test events, response delays, false recognitions, investigation duration, resource exhaustion and CPU cost. Test unauthorized access to private facts, duplicated reports, contradictory evidence, streaming, concurrent incidents and regression of Bounty payments/capture-reward separation. All new thresholds and timings are implementation proposals, not final balance.

<a id="sec-4-19-11"></a>
#### 4.19.11. Custody and Recovery Algorithm

1. Lock the affected resident's recovery transition; capture pursuit/custody context before clearing combat references.
2. Identify valid unresolved incidents and outstanding sentence obligations; use physical custody state and active authorized pursuit rather than outstanding sentence alone. Compute destination under [§4.19.3](#sec-4-19-3)–[§4.19.5](#sec-4-19-5).
3. Build a disposition plan for every carried item, walking bag contents once. Distinguish loss, locker return, retained item and evidence/personal custody.
4. Build ordered money postings. For combined death/arrest: lose current cash once, assess and settle the death fee first, then the arrest fee; assess each full amount once, settle up to remaining Checking, and persist each unpaid balance under its own obligation ID.
5. Validate locker/custody destinations. Institutional recovery storage must have an explicit overflow/reclaim container; inability to fit may not delete retained property.
6. Commit finance, inventory, equipment, legal/custody state and recovery position as one recoverable operation. Reserve a safe destination if the interior must load afterward.
7. For death, run the persisted presentation stages in [§4.19.9.1](#sec-4-19-9-1) before revealing the committed recovery position; publish one outcome summary with losses, fees, returned items, destination and remaining obligations. Living formal arrest uses its own booking presentation.
8. On retry/reload, resume from the committed stage or return its existing result. Do not rerun losses or issue another uniform.

The same pipeline handles ordinary death, pursuit death, formal arrest and custody death with different policies. Do not maintain separate incompatible recovery systems for each.

<a id="sec-4-20"></a>
### 4.20. Buildings, Security and World Objects

For geographic requirements and the facility catalog, see [Section 3](#sec-3).

**Subspecifications:** [Building lifecycle, ownership and simulation](#sec-4-20-1) · [Security architecture](#sec-4-20-2) · [Observation, recording and law integration](#sec-4-20-3) · [Shared interactable object specification](#sec-4-20-4) · [Implementation contracts and integration](#sec-4-20-5) · [Facility behavior contracts](#sec-4-20-6)

<a id="sec-4-20-1"></a>
#### 4.20.1. Building lifecycle, ownership and simulation

A building definition declares exterior/interior template refs, entrance links, navigation anchors, zones, service types, permitted operators, opening schedule, workstations, storage, security profile and fallback access. A building instance owns stable location and operational records, not duplicated inventories or resident state. Separate title owner, tenant/operator, service manager, security custodian and faction territorial influence. Public facilities are institutionally controlled and cannot be bought by players or criminal factions; public staff authority follows qualification, duty and permissions. Eligible private premises may be owned or leased by players, NPCs or factions. Ownership of a building does not transfer its tenant's business, goods, employees or money. Territorial influence grants no legal title or automatic access.

| Dimension | Required behavior |
|---|---|
| Operating state | Open, closed, temporarily suspended or vacant; derived from schedule, staffing, service condition and authorized restrictions. |
| Access | Public, staff-only, owner/tenant, restricted security, evidence or custody zones; each door validates the resident's permissions and current context. |
| Staffing | Existing employment and task services assign finite workers, shifts, service stations and guards; absence affects service availability. |
| Commerce | Existing inventory, supplier, account, wage and transaction services; no building-local duplicate economy. |
| Ownership | Transfer title or lease through validated funded agreement; preserve occupant rights, custody, case records, items and existing obligations. |
| Incidents | NPCs respond through existing perception, tasks, law and emergency systems; closures have reasons, expiry/review and fallback essential access. |

Paradiso requires two eligible private building title-transfer scenarios (one residential and one commercial) in addition to commercial leasing and management; use a simple fixed-price authorized sale, not a property-market simulator. The seller must own the title; buyer funds and eligibility, agreement terms, existing lease and authority revisions are checked before atomic settlement. No automatic eviction or restocking. Initial fixed prices: $2,500 for the residential unit and $5,000 for the commercial unit, paid from Checking, tax-exempt. The seller receives the actual price; both transactions preserve existing leases and separate business assets. The residential unit includes a bed, wardrobe, locker and valid safehouse spawn. Basic recurring ownership maintenance is required under [§4.6.6](#sec-4-6-6); mortgages, auctions, utilities, structural construction and dynamic market valuation remain later scope. When a building changes operator, revoke obsolete access and cancel invalid reservations without deleting physical items or historical evidence. Offscreen operations use the same schedule, inventory, ledger and permission contracts; never execute a loaded and abstract service twice.

<a id="sec-4-20-2"></a>
#### 4.20.2. Security architecture

Most authored buildings have Alarm, CCTV or both; the catalog defaults above provide that coverage. A profile declares independent alarm and surveillance capabilities, a combined panel required in one building with both systems, assigned NPC security duties and permitted knowledge recipients. Basic/medium/high profiles are data-driven content presets for device count, staffing and response policy, not additional wanted levels. A security alert is a scoped observation, not automatic identification, guilt, warrant or arrest. Security interactions operate through the defined device states and access permissions.

| Component | State / behavior |
|---|---|
| Alarm | Enabled/disabled, idle/alert active; configured incident events may trigger an alert while enabled. Acknowledgment/silencing and delivery are separate. |
| CCTV camera | Authored directional field of view, visibility/occlusion checks, operational/disabled/damaged state. Captures observable attributes only. |
| CCTV recorder | In-world computer with VHS-style recording presentation; stores bounded observation records per linked camera, not required literal video rendering. |
| Alarm panel | Building-bound F interaction; displays installed capabilities and allowed actions, confirms enable/disable and plays contextual SFX on committed state change. |
| Security NPC | Staff/guard tasks to assess alerts, inspect devices, review available recordings, report incidents and perform authorized repairs. |

Alarm and CCTV can be enabled independently when both exist. A panel changes only capabilities explicitly assigned to it, never another building or unlinked camera. A damaged camera does not become operational merely because a panel is enabled. Camera damage uses existing combat/environmental hit resolution; damaged state persists and generates a property incident where applicable. Repairs consume a configured funded maintenance task and restore only the affected device after completion. No universal disabling button or actual video encoding requirement.

<a id="sec-4-20-3"></a>
#### 4.20.3. Observation, recording and law integration

Separate sensor observation, local recording, authorized live delivery and collected evidence. Cameras use spatial filtering and the existing perception interface to emit bounded snapshots of observable appearance, clothing, visible equipment and incident association, with time, confidence, provenance and location. The surveillance channel in [§4.19.1](#sec-4-19-1) is a source of corroboration, not a duplicate bonus. Camera records never expose hidden inventory, legal identity or private relationship data. Live delivery is available only on configured profiles with an assigned available recipient; the recipient receives a scoped observation through the shared communication service, not omniscient AI updates. An alarm can report a location or event category without identifying anyone.

| Transition | Result |
|---|---|
| Capture | Operational camera creates an available local recording with unique source lineage. |
| Live notification | Configured recipient acquires an observation independently of later recorder review. |
| Review / collection | Authorized NPC or player officer task acquires an available record into the Law evidence store. |
| Local deletion | Recorder interaction removes eligible locally stored records from future review; preserve a tombstone and any already acquired evidence. |
| Expiry | Scheduled retention archives/removes local availability under the same deterministic rules; acquired evidence remains governed by Law. |
| Damage or disable | Stops new observations from affected devices; does not retroactively remove existing records or delivered alerts. |

The player may interact with the recorder GUI to delete selected eligible local footage before it is acquired by AI. The command requires ordinary access and context validation. The result makes the deleted footage unavailable as a source for future review, not the camera permanently useless. Future capture may continue if operational. Once an observation has been delivered live or collected, deleting its local counterpart cannot retract NPC knowledge, reports, evidence, cases, Heat or warrants. Other cameras, witnesses and physical traces remain independent. Review and deletion compete through recorder revision checks and deterministic event order; whichever valid command commits first determines local availability. An active review reservation is not acquired evidence until collection commits. A queued alert already delivered cannot be recalled by disabling its source. Unauthorized interference can create its own incident, which becomes known only through valid discovery. No automatic star increase merely for pressing F.

Initial tuning defaults: store up to 64 incident-relevant observation records per recorder, with one in-game day of local retention; use a deterministic oldest-first expiry/overflow policy and preserve acquired evidence independently. These limits are proposals; profile memory and fairness before finalizing. Offscreen capture uses authored visibility/encounter context and bounded task simulation; if observation cannot be justified, do not invent footage or identity. Reconcile pending notifications, recordings, review tasks and device damage across streaming and reload. UI shows only locally accessible device state and communicated alerts, not secret investigator progress.

<a id="sec-4-20-4"></a>
#### 4.20.4. Shared interactable object specification

Use KLASP direct F interaction (required default; bindable/controller equivalent) or a focused action when its activation policy requires targeting. There is no separate E direct interaction path. Each placed object has stable ID, building/zone reference, interaction anchor, range/visibility constraints, access policy, capability configuration and optional UI/SFX/animation refs. Prompts describe the valid action; revalidate at execution, not only prompt display. Ordinary ATM, wardrobe, panel and recorder GUIs are modal under [§5.4](#sec-5-4); closing releases input/time ownership. Confirm mutations through the owning service; stale or interrupted commands fail without partial change. No remote interaction from phone or global menu.

| Object | Required GUI / action | Authoritative integration |
|---|---|---|
| ATM | Balances, cash capacity, funded reserve, amount, confirm cash↔Checking and Checking→Savings deposits; opened/locked status, receipt/history | Economy; no account opening or withdrawal, no fees, no direct Pocket Cash↔Savings path |
| Alarm Panel | Installed capability states, enable/disable controls, confirmation and success/failure SFX | Building security; no UI-owned device state |
| CCTV Camera | Directional world prop with observable damage feedback; no remote viewing by default | Perception, combat and security services |
| CCTV Footage Computer | VHS-style local clip list, camera/time labels, available record preview and confirmed local deletion | Recorder store; Law owns acquired evidence |
| Wardrobe | Owned garments, preview, equip, save/rename/overwrite/delete and select up to ten custom outfits | [§4.3](#sec-4-3) equipment and inventory; no duplicate clothes or global access |
| Bank teller | Open Checking for $50 Pocket Cash; open Savings with $500 from opened Checking, deposit/withdraw via permitted routes, review history, pay selected outstanding fees; show service hours | Economy; staffed 09:00–17:00; explicit confirmation, no remote access or loan system |

Physical object destruction or access revocation closes affected sessions safely. Device prompts and status indicators use text/icon alternatives to color and sound. ATM is an interface to shared resident bank accounts and funded physical currency reserves, not a separate player cash ledger or unlimited loot container. Wardrobe presets remain per resident, not per object. Store fitting rooms retain existing buy-and-equip behavior. Object art, animations and sounds are required; placeholders are permitted but must communicate state and outcomes clearly.

<a id="sec-4-20-5"></a>
#### 4.20.5. Implementation contracts and integration

The names below are proposed logical interfaces, not verified Astratto or ProjectRPG APIs. Implement game-layer adapters against audited engine interfaces; use existing service equivalents when present.

| Record | Minimum fields |
|---|---|
| County / Facility | countyId, districtIds, jurisdictionId, facilityId/type, buildingId, service anchors, institution/operator, fallback refs |
| BuildingDefinition / Instance | definitionId, buildingId, county/district, exterior/interior refs, portal/zone IDs, schedule, title/lease/operator refs, service and security refs, operational state, revision |
| AccessZone / Interactable | zoneId, access policy, buildingId, objectId/type, anchor/portal refs, capability refs, active state, revision |
| SecurityProfile / Device | profileId, capabilities, recipient policy, deviceId, buildingId, type, linked device IDs, enabled/condition state, camera pose/visibility config, revision |
| SecurityAlert | alertId, sourceId, buildingId, observation refs, created/delivery time, recipient scope, delivery status, event lineage |
| Recording / Recorder | recordingId, recorderId, cameraId, observed time, attribute snapshot/confidence, incident/lineage refs where known, availability state, expiry, revision; recorder capacity and linked IDs |
| OwnershipTransfer | requestId, buildingId, seller/buyer, title/lease revisions, price/ledger refs, authority, outcome |
| ServiceSession | sessionId, actor/object/service refs, reservation, expected revisions, state, commit ID |

Building service owns facility/zone/operating records; existing property service owns title/lease/access agreements; security service owns device and local recorder state and alert delivery requests; Law owns acquired evidence and adjudication; Tasks owns assigned staff/guard/repair/review work; Economy and Inventory own funds and goods. UI and rendering consume read models only. Cross-domain writes use [§6.3.3](#sec-6-3-3) staged commands, event deduplication and atomic persistence.

```text
KLASP -> validate actor, context, object, access, revisions
                       -> route to owning service -> stage/commit -> scoped event
Camera perception -> security observation -> local recording and/or scoped delivery
NPC review task -> validate local availability -> Law evidence acquisition
Building schedule -> service availability -> NPC task reassignment and access projection
```

Suggested commands: EnterBuilding, RequestService, TransferTitle, ChangeSecurityState, RecordObservation, DeliverAlert, ReviewRecording, DeleteLocalRecording, ApplyDeviceDamage, CompleteRepair. Include request ID, actor or system authority, target ID, expected revision and context. Suggested committed events: BuildingEntered, ServiceAvailabilityChanged, TitleTransferred, SecurityStateChanged, SecurityAlertDelivered, RecordingCreated, RecordingDeleted, EvidenceCollected, DeviceDamaged, DeviceRepaired. Preserve lineage across recording, delivery and evidence; duplicate events cannot multiply confidence. Do not grant permissions or remove legal liabilities in a UI callback.

Persist county/facility mappings, building/zone identities, title/lease refs, opening/closure state and reasons, device condition/configuration, local recordings and tombstones, pending alerts, delivery receipts, task reservations, session commits and revision/deduplication state. Rebuild transient scene nodes and camera handles from stable IDs. Save/load cannot repair devices, refill stock, resurrect deleted footage or replay payments. For legacy saves, derive IDs from authored stable placement mappings, preserve existing property and case IDs, and initialize only genuinely new devices from definitions; log unresolved references and stop unsafe migration. Content validation rejects missing entrances, duplicate IDs, orphan links, invalid jurisdiction, absent essential facilities, more than one prison, impossible access routes and functionless authored buildings.

<a id="sec-4-20-6"></a>
#### 4.20.6. Facility behavior contracts

| ID | Resulting behavior |
|---|---|
| B01 | Every authored building has a valid function; county contains four mandatory facilities; exactly one State Prison; all catalog types usable in Paradiso. |
| B02 | Enter/exit and stream buildings in both cameras; resident, time, items, zone access and device IDs remain coherent. |
| B03 | NPC schedules open/close services, staffing affects availability, closures retain essential fallback and expire correctly. |
| B04 | Player/NPC/faction eligible lease/title operations preserve stock, money and tenant rights; public facility purchase rejected. |
| B05 | All five existing object types and bank teller service function through common interactions; cash cap, teller-only Savings opening/withdrawal, ATM deposits and ten-outfit limit pass regressions. |
| B06 | Alarm-only, CCTV-only and combined scenarios behave independently; alerts reach only authorized recipients, never reveal private identity. |
| B07 | Local deletion before collection removes that source from later review; live/collected evidence remains; independent witnesses and new capture still work. |
| B08 | Damage and repair persist; enabling a damaged device does not repair it; invalid or stale command changes nothing. |
| B09 | Concurrent review/deletion resolves once; lineage prevents duplicate evidence confidence; known cases and warrants survive device changes. |
| B10 | Each facility completes a real service; pawn and all gambling games settle actual funded transactions once; both Casino and Street GUIs use the same rules; interrupted sessions do not duplicate assets. |
| B11 | Loaded/offscreen tasks, pending alerts, retention, closure and ownership changes survive sleep/save/reload without hidden observations or duplicate settlement. |
| B12 | Integrated resident visits bank, shops, wardrobe and warehouse, encounters a security incident, experiences evidence-driven police response and resumes ordinary life after valid disposition without manual repair. |

Initial camera sampling: reuse nearby perception budget (10 Hz under [§4.19.10](#sec-4-19-10)), spatially filter candidates and emit only relevant observations. Do not render every camera to a live texture or scan all residents every frame. 

<a id="sec-4-21"></a>
### 4.21. Casino and Gambling System

<a id="sec-4-21-1"></a>
#### 4.21.1. Scope, venues and access

Gambling is elective fictional-currency gameplay, a civilian business and a shared foundation for Italian Mafia activities. All ten casino configurations (three slot types, Three Card Poker, Texas Hold'em, Blackjack, Dominoes, Roulette, Craps and Baccarat), Italian Lottery and the retained informal even/odd game are current release requirements, proven first on DevMap. No real-money purchase, redemption, external gambling, credit, automatic wagers or mandatory gambling progression. Use the same authoritative rules at commercial casinos, private rooms, social clubs and eligible street stations. Venue authorization, operator, funding, equipment and presentation are separate from rules. Private nonwagered games remain available without gambling permissions.

Provide a flagship NPC-operated casino in Mirage Row, Suerte, with all ten configurations represented; a smaller transferable casino in Coral Mile, Paradise City, initially with Classic Slots, Blackjack and a shared convertible card table; and eligible street/social-club anchors in all four counties. The transferable casino is an additional authored commercial ownership scenario, not a broad property market or structural construction system. A station requires actual equipment, reachable seats/standing anchors, valid access and staff where applicable. KLASP offers Play/Join, Spectate, Rules, Leave, Buy/Redeem Chips, Purchase/Check/Redeem Ticket and authorized Manage Casino at relevant targets. NPC and player use the same eligibility and reservations. Default casino hours 12:00–02:00; street venues use their own scheduled availability. Existing rounds finish or suspend safely at closure; no new wagers after closing.

<a id="sec-4-21-2"></a>
#### 4.21.2. Money, chips, exposure and settlement

All amounts are integer dollars under §4.6.2; apply its rational rounding R once per winning wager, never fractional balances. Gambling is Pocket Cash funded only, directly or through casino-specific redeemable chips. Cashier exchanges actual cash for chips 1:1; denominations $1/$5/$10/$25/$100/$500, gray/red/blue/green/black/purple with visible numerals. Physical chips use stackable canonical inventory lots with issuer and denomination IDs; table stacks and machine credits are reserved custody positions of the same liability, not additional money. Change and conversion preserve exact value. No chips accepted by unrelated issuers, no automatic bank debit or bank redemption. Direct cash is supported at slots and street games; all modes use one settlement service. Cashier collects chips and releases matching funded cash atomically; capacity overflow remains a named funded claim, not a bank credit. Uncommitted chips may be carried/stored under inventory rules; death/arrest applies existing carried-property and evidence rules, with no automatic conversion into protected Checking. Committed wager outcomes and claims survive interruption; enforce actual lawful seizure and loss only once.

Reserve actual stakes before commitment and the maximum incremental house payout exposure across jointly possible outcomes, including jackpot and side bets. Existing redeemable chip liability, unsettled cash claims, escrowed prize pools, operating reserves and exposures are distinct, nonoverlapping reservations. Reject wagers that cannot be funded; do not rely on future losses or wagers. Convert reserved stake/liability into the winning claim or settled house revenue only on resolution. Return stake on pushes; stated odds below are net winnings unless explicitly total. Peer games reserve each contribution, distribute only collected pots and disclosed fees; never create money. Chip sales and jackpot contributions are not profit; gambling revenue is settled house winnings less paid/owed winnings (excluding returned stakes), plus earned service fees. Tax-exempt stakes/payouts and game fees under existing two-tax model; lawful hospitality/retail and employment retain ordinary taxes. Owner distributions follow §4.6.3 and cannot consume gambling liabilities. Reserve stationary cash sufficient for redemption, not merely bank balances; bank-funded capitalization requires actual cash withdrawal into authorized till. No hidden float replenishment.

<a id="sec-4-21-3"></a>
#### 4.21.3. Two authentic GUI versions and physical presentation

Every game, including even/odd and Italian Lottery, requires two complete, functional, visually distinct GUI skins: **Casino** and **Street**. Casino is an authentic professional gaming surface: felt layouts, precise printed bet markings, casino chips, dealer trays, card shoes, polished frames, restrained brass/wood accents and clear table signage. Street is an authentic informal physical setup: worn wood or folding table, cloth/mat, ordinary cards and dice, cash stacks or private tokens, handwritten rules and paper tickets. Do not merely recolor a generic menu. Use original Paradiso artwork, readable controls, actual game geometry and physical props; no copied casino branding. Venue selects default skin; accessibility can override presentation without changing rules, stakes, information, timing or outcomes. Both versions are mandatory finished assets, not deferred polish. Each skin must support all actions, legal targets, help, confirmation, public state, private hand, bet totals, turn indicator, funds, settlement, error and exit states. No global play-from-anywhere menu.

| Game | Casino GUI | Street GUI |
|---|---|---|
| Classic Slots | Three mechanical-style reels, illuminated payline, credit/bet meter, spin control and paytable | Compact tabletop three-reel machine, painted payline, mechanical buttons, cash-credit counter and printed payout card |
| Video Slots | Five-reel video cabinet, selectable paylines, wild/scatter legend and bonus panel | Portable electronic five-reel terminal, utilitarian screen, tactile controls and printed rules |
| Jackpot Slots | Premium reel cabinet, progressive prize display and contribution status | Compact linked or standalone prize cabinet, simple jackpot counter and paper prize notice |
| Three Card Poker | Felt Ante/Play/Pair Plus positions, three-card hand and dealer area | Three-card layout on worn tabletop, separate labeled cash/token piles, dealer cards |
| Texas Hold'em | Oval felt, seats, stacks, button, blinds, board, pot/side pots and raise control | Folding or wooden table, ordinary cards, cash/token stacks, handwritten stakes, same public/private state |
| Blackjack | Curved marked betting positions, shoe, dealer upcard, split-hand spaces | Plain table/mat with marked stakes, dealer pile and separate split hands |
| Dominoes | Finished gaming table, ivory-style tiles, score board and team markers | Worn tabletop, ordinary tiles, paper tally and team markers |
| Roulette | Authentic single-zero wheel and 0–36 grid, combination-bet hit targets, chip selection | Portable single-zero wheel and printed/hand-marked mat with identical valid positions |
| Craps | Full marked dice layout, point ON/OFF marker, shooter and chip positions | Dice tray/mat, compact labeled wager zones, point marker and cash/token piles |
| Baccarat | Player/Banker/Tie felt, shoe, card areas and score totals | Plain labeled mat, two card areas and handwritten score/wager record |
| Italian Lottery | Formal number-entry counter, draw board and printed ticket | Paper number slip, handwritten draw board and ticket receipt |
| Even/odd | Marked two-position token board | Simple labeled tabletop token draw |

Camera transitions from first/third person into seat-anchored close view; preserve physical avatar, world presence, input arbitration and line of interaction. Render card faces/backs, chips, dice, tiles, wheel and reels using the authoritative snapshot. Mouse/controller/keyboard navigation must support selecting exact bet positions, selecting denomination, editing uncommitted bets, confirming, rule help and leaving; no input timing changes random results. Display net winnings and total returns separately, actual remaining funds, game-specific odds/paytable and all rules before wager. Text and symbols supplement color; scalable text, reduced motion, skip/reduce reveal animation without changing time or outcome, and accessible untimed decisions consistent with shared world policy. Active sessions and decision panels are world-active, not modal pauses; ordinary pause menu retains existing clock policy. Default decision timer 30 action seconds when enabled; timeout checks if legal otherwise folds in poker, stands in Blackjack, folds in Three Card Poker, passes in Dominoes only when no legal move (otherwise deterministic legal move), and cancels uncommitted wagers elsewhere. No flashing inducements, false near misses, loss-chasing prompts or autoplay. Private cards are never visible to other participants or unauthorized spectators.

<a id="sec-4-21-4"></a>
#### 4.21.4. Slots (three distinct configurations)

All reels are sampled from saved independent uniform virtual stops; no visual physics or timing modifies results. Use symbol order C cherry, B bell, A bar, S seven, W wild, X scatter. Each configured reel strip contains the stated counts; shuffle strip order once from definition seed, persist version. Each spin is explicitly confirmed. Classic uses three reels, each with C/B/A/S counts 8/6/4/2 (20 stops); one line, stake $1–$5. Exactly three matching symbols pay total multipliers C 4, B 8, A 20, S 100; otherwise zero. Theoretical gross return 0.732 (5,856/8,000). Video uses five reels each with C/B/A/S/W/X counts 8/5/3/2/1/1; three visible rows from adjacent cyclic stops, up to three horizontal lines, $2–$20 per line. Left-to-right matching run of at least three, wild substitutes for C/B/A/S; highest eligible single award per line. Total multipliers for 3/4/5: C 2/4/10, B 3/8/20, A 5/15/40, S 8/25/80. Three or more visible scatters grant a single free spin of the same active lines; free spin cannot retrigger. Reserve worst-case combined award before spin; validate expected return by enumerating configured strips before release and reject any configuration with return above 100%. Jackpot uses Classic reel counts, stake $5–$25; C/B/A total multipliers 4/8/20; S triple wins the entire displayed funded jackpot instead of fixed award. Initial pool $250; contribute R(stake × 5/100) per spin, include contribution before reveal, reserve pool separately and reset only from actual operator funds. Disable station if reset funding unavailable. Display actual pool and changing expected return; no guaranteed operator profit. Maintenance affects availability only. Persist machine ID, rules version, counters, condition, spin/reveal state and pool membership. No inter-issuer pools.

<a id="sec-4-21-5"></a>
#### 4.21.5. Three Card Poker

One dealer, up to six independent seats; standard 52-card deck shuffled per round; Ante $10–$100, Play equals Ante, optional Pair Plus same limits. Deal three cards to each participant and dealer; choose Fold or Play. Dealer qualifies queen-high or better. Hand order high to low: straight flush, three of a kind, straight, flush, pair, high card; A-2-3 lowest straight, Q-K-A highest. Compare rank and kickers, suits never break ties. Fold loses Ante; Pair Plus resolves independently. Dealer not qualified: Ante wins 1:1, Play pushes. Qualified: both win 1:1 on higher hand, lose on lower, push on tie. Ante bonus pays 5/4/1 for straight flush/trips/straight when Play committed, independent of dealer comparison. Pair Plus net 40/30/6/3/1 for straight flush/trips/straight/flush/pair. Reserve maximum across each possible outcome before accepting Ante/side bets and validate Play funding separately; do not force Play.

<a id="sec-4-21-6"></a>
#### 4.21.6. Texas Hold'em

No-limit cash game, 2–6 actual persistent residents; default blinds $5/$10, buy-in $100–$1,000, no credit. Standard 52-card deck shuffled each hand, rotating button, heads-up button posts small blind and acts first preflop. Deal two private cards each, burn before flop/turn/river, reveal 3/1/1 community cards; betting preflop, flop, turn, river. Check/call/bet/raise/fold/all-in with legal turn, minimum full raise and reopening rules; short all-in does not reopen action for already-acted players unless cumulative full raise reached. End uncontested hand immediately. Evaluate best five of seven: straight flush, four, full house, flush, straight, three, two pair, pair, high card; ace-low wheel; compare kickers, no suit tiebreak. Construct side pots by contribution tiers; folded contributions remain, only eligible nonfolded contributors win each pot; return unmatched excess; odd dollars go clockwise from button among tied winners. Casino cash-game service fee 2% of settled contested pot, rounded down, capped $5 per hand, no fee without flop; allocate across pots without negative return. Street private social games default zero fee. Players may join/leave between hands, withdraw uncommitted stacks, never remove committed pots. Tournament mode: 2–6 entrants, $100 entry, equal 1,000 nonredeemable tournament units, blinds 10/20 doubling every five completed hands; winner receives entire funded prize pool, no cash exchange of tournament units. Scheduled tournament requires actual entrants and available time; abort before start refunds all entries. After start, departure forfeits tournament seat, stack removed at next hand boundary; if no eligible winner refund remaining prize pool to original entrants proportionally with deterministic integer remainder. Preserve actual cash claims. NPCs use legal information and actual budgets ([§4.21.12](#sec-4-21-12)).

<a id="sec-4-21-7"></a>
#### 4.21.7. Blackjack

Six-deck shoe, 1–6 independent seats, $10–$100 initial wager. Shuffle before first round and after crossing 75% penetration at next round boundary; reshuffle early if worst-case legal draws exceed remaining cards. Dealer hole card, peek on ace/ten; dealer stands on all 17. Aces 1 or 11, face cards 10; natural two-card 21 pays 3:2 net using R; ordinary win 1:1, push returns stake, bust loses. Dealer natural beats nonnatural 21; both natural push. Hit, Stand, Double (first two cards, one additional card and stand, equal additional stake), Split equal ranks up to four hands with separate funded stake; split aces receive one card each, no resplit aces, no double after split; split 21 is ordinary win. No insurance or surrender initially. Deal shared shoe in seat order and resolve dealer once. Preserve discard and shoe order; timeout stands.

<a id="sec-4-21-8"></a>
#### 4.21.8. Dominoes

Standard double-six 28 unique tiles; Draw and Block for 2–4 players, Partnership Block for four in opposite teams. Deal seven tiles each, remaining boneyard; first round highest double held starts, otherwise highest total with deterministic seat tie; subsequent round previous winner starts. Match either open end; no spinner branches. Draw mode draws until legal or empty, then passes; Block passes immediately if no legal tile. End on empty hand or all consecutive passes. Lowest remaining pip total wins blocked round (team total in partnership); tied minimum scores zero. Winner scores opponents' remaining pips for empty hand, or opponents' pips minus own for blocked round, floor zero. Single round or target 50/100/150; first to target wins, simultaneous tied target continues. Optional $0–$100 equal funded stake each; winner/team receives pool, team splits with deterministic remainder; tied single round refunds stakes. No default house fee. Private social play requires no wager. NPC tile knowledge limited to own hand, public board and observed draws/passes.

<a id="sec-4-21-9"></a>
#### 4.21.9. Roulette and even/odd

Single-zero European wheel, 37 equiprobable pockets; red/black standard layout, zero neither. $5–$100 per bet, up to eight active participants, maximum total $500 per participant per spin subject to house exposure. Straight 35:1, split 17:1, street 11:1, corner 8:1, six-line 5:1, dozen/column 2:1, red/black, odd/even and low/high 1:1; legal zero combinations only by defined board geometry. Zero loses all outside even-money bets. Open bets, confirm, close betting, commit result, reveal wheel and settle shared result. Standard even/odd informal game is separate: two equiprobable token outcomes, fixed $10, net win $10; same funding and persistence rules.

<a id="sec-4-21-10"></a>
#### 4.21.10. Craps

Up to eight participants, two independent fair six-sided dice, rotating shooter; $5–$100 per bet, $500 combined exposure per participant. Come-out Pass wins 7/11, loses 2/3/12; Don't Pass inverse except 12 push. Other totals establish point (4/5/6/8/9/10); Pass wins point before 7, Don't Pass wins 7 before point. Come/Don't Come use identical rules on subsequent rolls with independent point tracking. Field resolves one roll: 3/4/9/10/11 net 1:1, 2/12 net 2:1, others lose. Place 4/10 pay 9:5, 5/9 7:5, 6/8 7:6 on number before 7; off on come-out; removable before roll. Odds on established line/come points up to original stake, true odds 2:1, 3:2, 6:5 for 4/10, 5/9, 6/8; lay odds inverse; round once per bet. Contract bets persist until resolved; no cancellation to avoid losing roll. Shooter rotates after seven-out or departure at safe boundary. Dice animation reveals committed results; no timing skill. Close to new wagers and resolve existing contracts through scheduled rolls using saved stream even if shooter leaves.

<a id="sec-4-21-11"></a>
#### 4.21.11. Baccarat

Punto Banco, eight decks, $25–$250 per wager, six seats. Score modulo ten, aces 1, tens/faces 0. Natural 8/9 stops draw. Player draws on 0–5, stands 6–7. If Player stands, Banker draws 0–5; if Player draws, Banker 0–2 always draws, 3 draws except Player third 8, 4 draws on 2–7, 5 on 4–7, 6 on 6–7, 7 stands. Player net 1:1, Banker net 95:100 (R once), Tie net 8:1; Player/Banker push on tie. Same saved shoe/discard/penetration policy as Blackjack. No player card choices; bets lock before shared deal.

<a id="sec-4-21-12"></a>
#### 4.21.12. Resident AI and autonomous operation

Extend existing personality preference/activity records with game interests, skill (0–100, seeded default 50, ordinary 25–75), aggression, patience, bluff tendency, risk tolerance and session time/spending limits. These are bounded game-specific decision inputs, not a second temperament or authority. NPCs decide visit eligibility from needs, schedule, travel, discretionary budget after obligations, interest and actual seat availability. No simulated customers outside the 500 admitted residents. NPC poker evaluates legal hand strength, public board/pot, own stack and observed history; skill affects estimates, not cards or hidden knowledge. Bluff decisions use saved bounded random draws; NPCs cannot read undealt cards or another participant's private state. Dominoes uses matching legal moves and public inference. Other games follow legal actions and preferences; dealer follows exact rules. Wins/losses change real funds, not automatic affinity; shared social experience follows §4.5.7 and personality memory rules. Invitations, rivals, conversations and return visits use known relationships. Respect session limits, work and needs; no hidden replenishment, forced loss chasing or infinite attendees.

Offscreen uses the identical rules, action validation, event times and settlements with reduced animation and bounded decision work. Schedule only actual occupied stations; no fabricated revenue averages. Streaming changes presentation ownership at a revision boundary, never executes a second round. Sleep advances eligible events through shared clock; pause/offline does not. Limit initial authored casino floor to 12 stations flagship and six smaller, activate only funded staffed stations; no requirement to fill every seat simultaneously. Preserve emergency and essential labor priority.

<a id="sec-4-21-13"></a>
#### 4.21.13. Ownership, staffing and management

Eligible resident or faction entity may own or manage a casino through existing title/lease, ownership shares, employment and authority. Initial transferable casino scenario offers an authored lease using existing $1,400 weekly shop lease and separately purchased existing equipment; no free equipment transfer. Initial reference acquisition prices (pre-tax where retail): Classic $800, Video $1,500, Jackpot $2,500, convertible card table $500, dedicated poker/Blackjack/Three Card/Baccarat table $750 each, Dominoes $150, Roulette $1,200, Craps $900, cashier station $500. Equipment fits authored anchors; no structural construction. Initial operating capital target $15,000 small casino, $60,000 flagship; targets not eligibility gates or free grants. Scenario ledger declares actual NPC capital, chips, inventory, staff and reserve sources. Opening requires actual funding and eligible staff, not target capital alone. Eligible player can buy, sell, place, enable, disable and maintain owned equipment through authorized interactions; disabled stations preserve claims. Condition 0–100, decrease one per 100 completed rounds, unavailable at 0; funded technician repair restores 25 condition for $50 parts and actual task; no odds impact.

| Job | Gross base per 25.6 normal active minute shift | Function |
|---|---:|---|
| Cashier | $160 | Exchange and redemption |
| Dealer | $180 | Staff one occupied table |
| Attendant | $150 | Assist patrons and stations |
| Security | $200 | Existing observation and lawful response |
| Technician | $220 | Equipment maintenance |
| Supervisor | $240 | Coordinate authorized staff |
| Manager | $300 | Delegated schedules, equipment and finances |

Use existing wage, Union eligibility, tax, work-time and consent rules. Owners may do qualified work or delegate; no simultaneous incompatible tasks. Include playable cashier exchange and dealer round operation using the same rules; automation uses assigned staff. A manager cannot alter random outcomes, confiscate claims or distribute funds without authority. Management workstation GUI shows actual revenue, payouts, chip and jackpot liabilities, reserves, occupancy, schedules, wages, condition, opening/closure, transaction history and distributable realized profit. Casino/street management skins respectively professional office ledger and simple club ledger; same permission checks. Hospitality uses existing service systems. Closure, lease expiry, insolvency and title transfers preserve claims; suspend new wagers, settle committed rounds and retain funded redemption access via authorized cashier/reclaim interaction. No automatic debt forgiveness.

<a id="sec-4-21-14"></a>
#### 4.21.14. Italian Lottery and faction/private games

Italian Mafia operates the fictional Lotteria Italiana through its existing Social Club and authorized faction activity records. Initial in-game numbers game: select 000–999, $1–$25 stake, daily draw 20:00 world time, sales close 19:55. One equiprobable three-digit result, exact match net 499:1; no partial win initially. Each ticket is a canonical item referencing immutable entry ID, draw, selected number, stake, operator and status. Reserve maximum payout for all sold tickets sharing any possible winning number before acceptance; no unfunded tickets. Draw persists once, including offscreen; winner redeems via authorized contact, ticket consumed or marked redeemed atomically, overflow claim preserved. If operation cancels before draw, refund actual entries once; no reroll or retroactive cancellation after outcome. Ticket transfer follows item ownership/provenance; possession alone does not bypass seizure or authorization. No expiry of funded claims. Casino GUI version supports formal counter presentation of the same rules in eligible test/venue configurations; street version is default for faction lottery.

Private poker, dominoes, even/odd and other catalog games use identical engines at eligible equipment. Associates and Soldiers receive assigned tasks; Capos supervise authorized personnel; Underboss reviews delegated operations; Boss sets faction priorities. Actual membership, authority, business ownership and treasury records remain separate; no automatic personal access to faction funds. Faction proceeds accrue to actual operator account, personal rewards require funded assignment. Commercial casino ownership is compatible only under existing membership/employment restrictions. Define fictional venue classifications: licensed commercial, lawful private social, unauthorized commercial and prohibited faction lottery. Government grants/revokes commercial permission through existing scoped authority and recorded decision; no extra tax, fee or faction. Private noncommercial games lawful; unauthorized commercial operation and prohibited lottery are abstract authored offenses using existing evidence/case pipeline, not automatic Heat from membership or attendance. No real-world operational or evasion simulation. Existing police procedures and authorized evidence determine consequences; no private data exposure or automatic seizure without lawful action.

<a id="sec-4-21-15"></a>
#### 4.21.15. Engineering, persistence and validation

GamblingService owns game definitions, stations, sessions, rule state, random streams, rounds, wager/settlement references, shoe, reel, wheel, dice, tile and lottery state. Economy owns funds, reservations, liabilities and settlement; Inventory owns chips/tickets/equipment; Business owns operator and permissions; Personality supplies decisions; Task/Clock owns scheduling; Law owns cases. Use common command envelope for JoinGame, LeaveGame, ExchangeChips, CommitWager, GameAction, ResolveRound, RedeemClaim, BuyLotteryTicket, ResolveDraw, ManageStation and SetVenuePermission. Validate actor, station, rules version, revisions, turn, access, funds and unique event IDs. Atomic reservation and outcome commitment, one settlement per wager; animations are read-only projections. Random outcome saved before reveal, deck order before first draw; no rerolls on retry/load or presentation change. Save active state at stable action boundaries, not transient animation; retain previous valid checkpoint if interrupted. No extra offline processing. On danger/arrest/closure/departure release uncommitted reservations, apply game-specific default decisions to committed hands, continue shared dice contracts and pending draws; settle or suspend with funded claims. Never trap player in animation or grant immunity. Dealer absence suspends new rounds; committed rules-driven resolution proceeds without phantom staff when safe; otherwise resume from same state. Ownership transfer preserves issuer ID and liabilities; migration preserves existing cash and resolved wagers and completes old committed rounds with old rules before activating new definitions. No new funds/gear from migration.

Minimum records: GameDefinition/version, Venue/operator/permission, Station/equipment/seat anchors/condition, Session/participants/turn/revision, Round/random cursor/public-private state, Wager/escrow/exposure/settlement, ChipLot/issuer/liability reference, JackpotPool/reservation, LotteryDraw/Ticket, AI preference/knowledge references, equipment and management agreement references. Persist all committed state and reconstruct GUI/camera from snapshot; both skins use one command API and public/private projection. Use integer checked arithmetic, exact combination/rule tests, bounded event queue and no all-pairs NPC scanning. Asset requirements: three slot cabinets in both skins, seven table types in both skins, complete 52-card faces/backs, 28 tiles, six chip denominations, dice, wheel/mats, paper tickets, cashier/office/club props, seating, dealer/participant animations, audio, readable bet markers and accessibility variants. DevMap must validate every game and both skins, player-owned casino, autonomous NPC casino, lottery and private social venue before full four-county release. See §7.2.9.

<a id="sec-4-22"></a>
### 4.22. Sports, recreation and outdoor activities

<a id="sec-4-22-1"></a>
#### 4.22.1. Shared recreation lifecycle and venue contracts

All eleven activities are current release requirements, fully playable from entry to result and repeatable without a mission. A score, animation, random outcome or dialogue alone is not a playable substitute. Use original Paradiso art, names, audio and interfaces. The following numeric values are initial binding DarkProject configuration; calibrate feel using controlled gameplay tests, not presumed external engine constants. No multiplayer, playable vehicles or new resident population is required.

| Activity | Capacity / mode | Base fee and hours (world time) | Session limit (active minutes) |
|---|---|---|---|
| Basketball | 1, freestyle or timed challenge | Free, 07:00–20:00 | Freestyle 15; challenge 2 |
| Bowling | 1–2, 5 or 10 frames | $8/player, 12:00–02:00 | 15 / 30 |
| Pool | 2, eight-ball | $5/table, 12:00–02:00 | 10 |
| Darts | 1–2, 301 | $3/board, 12:00–02:00 | 20 |
| Golf | 1–4, nine holes | $20/player, 07:00–20:00 | 20 |
| Miniature golf | 1–4, nine holes | $5/player, 07:00–20:00 | 20 |
| Tennis | 2, singles | $5/player, 07:00–20:00 | 30 |
| Cage fighting | 1 contestant, sequential opponents | $100 entry; $50 spectator, 18:00–02:00 | 20 |
| Wrestling | 2, singles | Free practice, 06:00–22:00 | 10 |
| Fishing | 1 per station; companions nearby | Free access; own/borrow gear, 05:00–21:00 | 15 |
| Hunting | 1 per permit session; companions nearby | Free access; own/borrow gear, 05:00–21:00 | 20 |

Fees are pre-tax lawful retail charges, paid by disclosed payer through §4.6; free access does not grant equipment ownership. Cage fighting rewards and hunting submissions are funded contracts, not casino wagers; optional betting is excluded from this activity and remains governed by §4.21 where explicitly supported. Other activities have no default cash prize. Reserve actual station, participants, equipment and funded maximum prize before confirmation. Equipment loans are canonical item custody transfers with return/reclaim; no duplicate balls, rods, clubs, weapons or clothing. Fixed venue gear may instead be a reserved prop. At least one operational station of each activity is required in DevMap and Paradiso; multiple activities may share a facility with separate stations. Pedestrian routes reach every tee, shore, court and arena.

Entry: approach anchor through KLASP → choose mode/opponent/fee → confirm → reserve and settle fee once → equip/stow through existing safe action rules → stage participants and camera → interactive play → evaluate authoritative outcome → settle/record once → replay with new session or exit. Show instructions on first use and on demand. Camera changes never grant hidden information. Keyboard/mouse and controller have equivalent remappable actions; analog gestures have accessible digital alternatives with identical attainable outcomes. Active play runs at normal simulation scale; modal pause freezes all timers and physics. No social dilation, Focus, firearm selector or unrelated interaction while an exclusive sports action owns input. Hunting retains ordinary combat context and time policy except during explicit submission. Fishing permits safe cancel; no sleep during active sessions. World time, needs and obligations continue; venue closing blocks new starts, and reserved games may finish until their cap unless actual access is revoked. Weather may suspend unsafe outdoor play and permit reschedule. No invulnerability outside explicitly sanctioned nonlethal arena damage rules.

Use active-second caps and timers, never world-hour conversion. At cap stop new actions, resolve already committed physical actions within a five-second settling grace (otherwise record interruption). Pool draws if unresolved; darts uses remaining score; bowling compares completed equal frames; golf/miniature golf compares completed equal holes then strokes (no completed equal holes = draw); tennis compares completed sets, then games in current set, then points in current game, tie draw; cage fighting and wrestling do not award victory without achieved win condition; fishing/hunting retain committed catches/submissions. Unstarted reservations refund only actual paid refundable deposits; started fees remain paid. Departure, danger, death, custody, access loss or invalid equipment interrupts, records reason, releases input/camera/gear/reservations and never awards unearned wins. Save at stable checkpoints and during active physical states by snapshotting all authoritative state, or defer save with a clear indicator until a bounded stable boundary; never reroll an outcome on reload. NPC-only activities use same rules, resources and seeded decision model, with abstract resolution only when unobserved; observed transitions restore valid state. Existing social motivation and affinity apply once per meaningful completed outing, not per shot or reward. Solo play reduces recreation drive without affinity.

<a id="sec-4-22-2"></a>
#### 4.22.2. Basketball

Solo half-court shooting is the required mode, not a five-on-five simulation. Pick up a reserved ball at a playable hoop; the character enters dribble locomotion with ball-hand IK and floor bounce synchronized to animation. Move freely within the court, perform stationary dribble tricks with a separate contextual action, or shoot. Shoot press starts a jump and automatically turns toward the selected hoop; release launches at the animation's current release window. Initial jump duration .8 s, ideal release .40 s after takeoff, perfect window ±.06 s, good ±.15 s. Early/late release introduces signed height/direction error; farther shots amplify error. A held input beyond the window releases a poor shot rather than freezing the animation. Cancel before commitment only. Freestyle has no timer score pressure; challenge starts a 120-action-second countdown and cycles marked shooting locations from near to far. Award 1 point inside the marked close zone, 2 intermediate, 3 beyond the arc; next marker activates after a valid basket. Track shots, makes, best score and streak; no score for tricks alone.

Launch a physical ball from hand socket using a ballistic solution to the hoop at selected flight time, with timing-derived error and distance penalty. Use continuous collision against rim, board and ground, rolling friction and bounce; net is visual plus a valid scoring trigger. A basket requires downward crossing of hoop plane inside inner rim followed by lower trigger, once per shot ID. Upward crossing, rim-only impact and repeated bounce do not count. On miss or make, retrieve by approaching ball and interact; after out-of-bounds or five seconds inaccessible, reset ball to reachable court anchor without granting a point. Camera tracks character while dribbling, frames hoop on aim, follows committed ball briefly and returns to movement. HUD shows timer, score, marker and release feedback only in challenge. NPC practice can use same launch input model; no required competitive match.

<a id="sec-4-22-3"></a>
#### 4.22.3. Bowling

Offer half (five-frame) and full (ten-frame) ten-pin games, solo or two alternating residents. Approach camera behind bowler; left/right moves starting position along foul line, aim sets heading. Confirm stance, pull analog stick back, then push forward; digital alternative starts backswing and commits with timing-based power. Sample forward gesture speed and lateral component, clamp to configured launch speed 3–12 m/s and angle ±12 degrees. Release animation emits ball once at hand contact; early release is weak, invalid gesture returns to stance. Allow limited lateral influence during first half of lane travel, bounded by configured steering acceleration; thereafter ball rolls freely. Show speed and optional trajectory guide before release, never predict exact pinfall. Gutter channels capture ball; no input teleports it back.

Use ten independent rigid-body pins in triangular rack (1/2/3/4 rows), lane, gutters, foul line and backstop. Collision impulses propagate through pins; rolling friction, restitution and angular velocity are explicit tuning. Count fallen pins after motion settles below threshold for .5 s or bounded five-second recovery; standing pins remain for second delivery, fallen pins removed; reset all ten after frame. A foul delivery scores zero and restores pre-delivery standing arrangement. Each frame has two deliveries unless strike. Open = pins; spare = 10 plus next delivery; strike = 10 plus next two deliveries. Last frame grants one bonus after spare or two after strike, rack reset after strike or cleared rack; no extra frame. Perfect full game 300, half game 150. Pending bonuses remain visibly unresolved until next deliveries. Alternate after frame; at cap use fully completed equal frames with bonuses resolved from already valid deliveries, unresolved bonus contributes zero for cap comparison only. Display frame boxes X, /, dash, foul and running total. NPC chooses starting position and target based on standing pins, applies skill errors to release and steering, and uses same pin simulation. Test 12 strikes, all spares, gutter, foul, split and final-frame combinations.

<a id="sec-4-22-4"></a>
#### 4.22.4. Pool (billiards)

Two residents play eight-ball on a six-pocket table, with 15 numbered object balls and one cue ball. Rack triangle with eight in center, one solid and one stripe at rear corners, seeded remaining positions. Break from behind head line; legal break pockets an object ball or drives four object balls to cushions; illegal break gives opponent choice to accept layout or rerack. Eight on legal break is respotted; cue scratch grants ball-in-hand behind head line for next break-related shot. Table remains open until first legally pocketed group ball after break; if both groups fall, shooter selects group. After assignment, legal first contact is own group, or eight after clearance; at least one ball must pocket or any ball reach cushion after contact. Legal pot of own group retains turn; otherwise switch. Foul gives opponent ball-in-hand anywhere on table without overlap. Early eight, eight in wrong called pocket or eight with scratch/foul loses; legal called eight after clearance wins. Call pocket only for eight. No arbitrary outcome rolls.

Aim rotates cue about cue ball, inspect overhead/free table camera, adjust power 0–100 and contact offset within cue-ball disc (top, bottom, lateral English). Hold/drag backswing then forward release or equivalent digital power commit. Show first-contact ghost ball and short projected direction, not complete solved trajectory. Simulate cue impulse, spin, sliding-to-rolling transition, ball/rail restitution, pocket capture and cushion/spin interaction; continuous collision avoids tunneling. All balls must rest before next turn; no shooting during motion. Record first contact, cushion contacts, pocket order, scratch and final layout for rule evaluation. Shot clock 30 action seconds excludes settling; timeout is foul. At ten-minute cap unresolved match draws. AI ranks unobstructed legal shots, banks and safe position, then introduces skill-dependent direction/power/spin error. Score display shows assigned group, remaining balls, turn, foul reason and eight target. Restore ball-in-hand placement and pending shot events exactly on reload.

<a id="sec-4-22-5"></a>
#### 4.22.5. Darts

Start at 301 each, three darts per turn. Solo plays against own record; two players alternate. Standard clockwise sectors from top: 20,1,18,4,13,6,10,15,2,17,3,19,7,16,8,11,14,9,12,5. Outer double and inner triple bands multiply number; outer bull 25, inner bull 50, outside board zero. Aim from fixed over-shoulder/board view with continuous reticle sway generated by bounded smooth oscillation plus seeded low-frequency noise; directional input moves base aim. Focus once per turn for up to two action seconds reduces sway amplitude to 25% without stopping world time. Press throw captures actual reticle position at commit; animate dart flight and embed at corresponding board coordinate. Score by polar angle and radial band; boundary ties use a stable half-open interval convention. No auto-hit or random score assignment. A dart reaching exactly zero must be double or inner bull. Negative, remaining one, or zero on non-double bust restores turn-start score and forfeits unused darts. Third dart or bust switches turn. 30 active seconds per turn; timeout forfeits unused darts, max 20 turns per player and 20 active minutes; lower remaining score at cap wins, tie draw. HUD shows scores, three dart indicators, focus availability, hit label and possible checkout suggestion; clear darts at turn end. NPC chooses checkout/score target based on remaining score and uses identical impact evaluation with seeded aim error; never bypasses bust logic.

<a id="sec-4-22-6"></a>
#### 4.22.6. Golf

Nine-hole walking course with pars 3/4/5/3/4/4/5/3/4 (35 total), solo or up to four. Tee order follows previous hole strokes (first hole seeded order), farthest ball from cup plays next, ties stable participant ID. Choose club (driver, 3/5 wood, 3–9 iron, pitching/sand wedge, putter), normal/power/approach shot where eligible; show club range, lie, wind vector, target and estimated landing area. Default select suitable club by distance, allow override. Aim adjusts direction and target; pull back to start swing meter, push forward at desired power marker, then resolve accuracy timing at contact. Digital equivalent uses start/commit actions. Initial meter traversal 1.2 s, perfect ±3 percentage points, good ±10; early/late creates power and directional deviation. Apply directional spin during .8 s after contact, bounded per club. Putts use low-speed power meter without flight spin; show slope grid from actual terrain height gradients and moving slope indicators. No guaranteed cup capture.

Flight integrates gravity, wind, drag and bounded spin curvature; ground simulation uses surface-dependent bounce, friction and slope. Club definitions store launch speed range, loft, accuracy and spin limit. Fairway baseline, rough power .75, sand .60; putter restricted to ground-compatible lies. Wind derives from canonical weather snapshot, no movement-speed effect. Cup captures only within radius and speed threshold; fast putts lip out physically. Water/out-of-bounds +1 penalty stroke and return to last valid position; no free mulligan. Each committed swing counts one; ten strokes maximum per hole, record pickup at ten. 30 action seconds per swing; timeout counts one stroke without motion. Follow ball camera, overhead aim, return to lie; scorecard tracks hole strokes, par difference, total and penalties. Complete nine holes, lowest total wins, ties shared; cap uses shared rule. NPC plans club, wind compensation, target and putt line using same solver, errors and penalties; walk between lies, no cart or teleport. Validate slopes, hazards, different clubs, spin and simultaneous participant scorecards.

<a id="sec-4-22-7"></a>
#### 4.22.7. Miniature golf

Nine compact themed holes, initial pars 2/2/3/2/3/3/2/3/3 (23 total), solo or up to four. Reuse golf rolling/cup solver and scorecard, but putter only. Each hole supplies tee, cup, collision walls, ramps, surface tags, static obstacles, optional moving obstacles and reset zones; include straight, bank, ramp, narrow passage and moving gate examples. No wind or airborne club selection; ramps can launch ball briefly using existing physics. Turn order as golf; aim from stance, select power with hold/release timing meter (1.2 s traversal), fine aim and overhead inspection. Show predicted initial line only. Ball collides with walls and obstacles, rolling friction and slope change path, moving obstacles use saved phase and actual collisions. Cup capture depends on speed and radius; out-of-bounds adds one stroke and resets last valid position. Ten strokes/hole, 30 action seconds per stroke, cap 20 minutes, lowest total wins. NPC evaluates direct and bank routes with same geometry, power error and obstacles. Show current hole, stroke count, par, total and turn; walk to next tee. Never replace obstacle traversal with scripted success.

<a id="sec-4-22-8"></a>
#### 4.22.8. Tennis

Singles on regulation-shaped court, one player versus actual resident; choose easy/medium/hard and one, three or five sets (best-of, first to majority). Move freely in own court, aim with movement stick/mouse direction when preparing swing. Serve from alternating deuce/ad side behind baseline; initiate toss, press again at power marker, aim into diagonal service box. First fault allows second serve; second fault loses point; net let on otherwise valid serve repeats without fault. Rally has base shot, topspin, backspin and lob actions (controller south/east/west/north respectively), each with distinct trajectory and bounce; digital bindings remappable. Predict landing marker from actual ball trajectory (neutral white, topspin red, backspin yellow, lob distinct icon/color). Input near reachable interception window selects forehand/backhand animation; contact timing and position control accuracy, early buffered input expires after .3 s, unreachable ball misses. Topspin dives faster and rebounds higher, backspin stays low, lob clears forward opponent with slower high arc. Aim into open court, no automatic perfect returns. Ball must cross net, land in singles bounds, and be returned before second bounce; touching line is in. Volley legal after serve return, serve must bounce first. Use continuous collision with court/net/racket contact volumes; ball is not teleported to marker.

Scoring 0/15/30/40, deuce, advantage, two-point margin wins game. Six games with two-game margin wins set; at 6–6 use first-to-seven two-point-margin tiebreak. Alternate server each game; tiebreak first server one point then alternating two; change ends after odd games and every six tiebreak points. Match ends on majority sets or cap comparison. 20 action seconds to serve; timeout fault. Between points reset legal positions and show score/serve indicator. Camera behind player follows rally with clear court view and landing marker. AI predicts interception with skill-dependent reaction delay (.45/.28/.12 s), reachable speed, error (12/7/3 degrees), shot choice, recovery toward court center, and stamina from existing system. No reading future inputs. Save at point boundaries or full ball/rally snapshot. Test faults, lets, net, lines, second bounce, deuce, tiebreak and cap.

<a id="sec-4-22-9"></a>
#### 4.22.9. Cage fighting

Repeatable underground arena tournament: six rounds, three opponents sequentially per round, 18 bouts total, $100 entry, $4,000 funded championship prize; no partial prize unless separately authored funded contract. Spectator mode $50, observe actual matches without controlling fighter; no betting in this specification. Reserve 18 eligible distinct residents from existing population and feasible schedules, no anonymous reinforcements; if unavailable, decline championship or schedule later. No participant can be on simultaneous duty. Opponents enter one at a time; defeat triggers next opponent after three active seconds. Restore 25% maximum health between rounds, clamped to max; no resurrection or permanent injury reset. Escalate difficulty through skill and defense rather than invented extra health; initial matchmaking skill bands 25–40, 35–50, 45–60, 55–70, 65–80, 75–90 on a normalized 0–100 relevant competency projection. Select existing eligible profiles without modifying their skills to fit a bracket; defer if an eligible roster cannot be reserved. Use §4.18 targeting, punches, kicks, blocks, dodges, counters and locomotion, actual animation hit windows, stagger and recovery. Arena rules prohibit weapons, Focus and outside interference. Sanctioned hits use nonlethal competition damage, defeat at zero contest health or surrender, with actual fatigue and configured nonfatal injury reactions; ordinary outside attacks retain normal law/combat rules. Existing health service owns health, arena modifier prevents fatal sanctioned damage only, no free recovery outside rounds. Defeated opponent exits to recovery anchor with actual care if necessary; cannot reenter same session. HUD shows round, opponent count, health and clear exit/surrender. Cameras retain responsive combat movement. Fund prize before charging; settle once after all 18 defeated, release reserve on failure, no payout for abandonment. Legal status derives from configured venue permission and observed offenses, not automatic Heat. Test interruption, opponent absence, reward retry and health ceiling.

<a id="sec-4-22-10"></a>
#### 4.22.10. Wrestling

Repeatable one-on-one nonlethal ring activity with standing and ground grapples, distinct from strike-heavy cage tournament. Practice and scored match; first to two falls wins, ten active minutes cap, no default prize. Use existing movement/target/block/dodge; grapple input within aligned reachable range initiates contest only when both eligible. Startup .35 s, defender reversal window .25 s before lock; dodge or successful reversal returns to standing or transfers control. On lock, paired animation alignment uses reserved actor slots and bounded correction, never teleports through geometry. Controller directional input selects hold, takedown or escape; keyboard equivalent. Each struggle lasts up to four seconds, control starts 50/100; valid alternating struggle inputs add 5 control, opponent valid actions subtract 5, at most four accepted inputs per second per actor; stamina scales contribution .5–1 using existing stamina, no separate persistent needs meter. At 100 attacker gains control and can choose takedown; at zero defender escapes/reverses. Timeout breaks grapple. Ground control enables pin attempt; defender escape inputs use same struggle, three-second pin count wins a fall if not escaped. Rope/boundary contact breaks holds and resets standing; no ring-out victory. Submission-like hold may earn a fall through explicit surrender, never lethal damage. Fall resets positions and contest control, retains fatigue. AI uses same reachable inputs and cooldowns, chooses reversals based on skill and perceived state, not hidden button presses. HUD shows control meter, prompts, fall count, pin count and stamina; camera keeps both bodies visible. Interrupt releases paired animation ownership, both actors restored to valid locomotion; no duplicate fall after save. This repeatable ruleset is a binding original expansion. The struggle meter, pin and fall rules are competition-specific constraints on the shared persistent grapple controller in [§4.18.3](#sec-4-18-3), not a second combat engine. Its contest timing overrides ordinary grapple defaults; contact, physical compatibility, stamina and cleanup remain shared.

<a id="sec-4-22-11"></a>
#### 4.22.11. Fishing

Shore-accessible fishing at designated water habitats; no boat required. Equip owned or reserved rod, select actual bait/lure from inventory or venue loan stock. Aim at reachable water, hold cast to set distance (2–30 m), release to animate line/lure flight; invalid land casts retrieve without spawning fish. Bait consumed once on valid cast; reusable lure retains item identity. Wait or gently reel lure; local fish population, habitat, time and bait suitability determine seeded approach and bite delay (initial 3–25 active seconds). Nibbles produce float/rod movement, sound and optional vibration; firm bite opens .8 s hook window. Hook too early misses; late fish departs; valid hook begins continuous struggle. Fish alternates resistance (2–5 s) and recovery (2–4 s), with species stamina. Pull rod opposite indicated fish movement to reduce resistance and tire fish; reel during recovery using stick rotation or hold/tap alternative, same rate ceiling. Reeling against strong resistance raises line tension; ease input lets tension decay and fish may gain distance. Initial tension 20/100, break at 100 for .3 s, slack below 5 for two seconds while fish struggles permits escape. Rod angle, line length, fish stamina and tension are simulated continuously, with visual bend and line rather than mandatory numerical meters. At distance ≤1 m and low resistance, land fish with contextual input. Display species, weight and personal record; choose retain (requires grid capacity) or release; if full, release or cancel retention, never duplicate. Retain transfers one actual catch item and removes fish from local stock; release restores eligible population once. No automatic sale; existing lawful trade requires actual buyer funds and supported item. Initial species: bluegill, perch, largemouth bass, catfish, coastal mullet and snapper; authored freshwater/coastal habitat, weight range, bait preferences and resistance profiles required for each. Population finite, replenishes on saved daily ecological schedule within authored caps, separate from 500 human residents. Cancel retrieves eligible gear, preserves spent bait and completed catches. HUD/context prompts distinguish cast, bite, hook, struggle, reel and landing; camera shows rod, water and fish. No invented fish on reload.

<a id="sec-4-22-12"></a>
#### 4.22.12. Hunting

Repeatable designated wilderness activity, accessible on foot, unlocked by a short introductory tracking and photo-submission tutorial (skippable after first completion). Interact with authorized outfitter, reserve session and disclose allowed species, hours and rewards. Use existing inventory, legal weapon permissions, combat, perception and camera; no new gun class or free persistent weapons. Temporary equipment issue follows normal custody/return rules. Wildlife inhabits authored zones, moves, feeds, rests, detects disturbance and flees or defends according to species. Provide an animal-call interaction with finite cooldown (20 active seconds), audible feedback and approximate directional response only when an eligible animal is nearby; never conjure an animal. Tracking uses observable footprints/trail clues with age and actual animal provenance, not omniscient map pins. Weather visibility uses §3.1.2. Initial hunt species deer, boar, rabbit and coyote; protected/other wildlife may be present but cannot earn reward. Animal definitions include habitat, population cap, appearance, awareness and movement; finite seeded population and daily replenishment use same wildlife service as fishing, independent of human roster. Animals retain identity through streaming and save/load.

Harvest is evaluated by existing damage service; classify eligible animal as clean/standard/damaged using authored game-only damage event tags and carcass condition. No new real-world weapon or targeting instructions are required. Photograph eligible carcass with existing phone camera (no new app); validate visible subject, distance/framing, actual harvest ID and session eligibility; submit to outfitter through contextual interaction. One claim per harvest, no reward for duplicate photo or protected species. Initial base payments rabbit $10, coyote $20, boar $30, deer $40; quality multipliers .5/1/1.5 for damaged/standard/clean, integer rounding per economy rules; points 1/2/3 respectively. Fund payments from outfitter account before accepting claim; if unavailable show unpaid funded-claim policy only if reserve exists, otherwise decline before commitment. Three optional challenge tracks: species diversity (1/2/3/4 distinct species), quality (1/3/5/10 clean submissions), total points (5/15/30/60); milestones persist, no automatic cash reward. Session results show accepted photos, points, payment and challenge progress. Retain carcass only as canonical world object until submission/expiry; photo submission does not also create saleable meat. Noneligible conduct uses existing offense/evidence rules; danger can interrupt but committed claims persist. No mandatory transport, cooking or skinning subsystem. NPC hunting uses same eligibility, population, funding and claims; observable behavior uses normal world AI.

<a id="sec-4-22-13"></a>
#### 4.22.13. Engineering, persistence and acceptance boundary

RecreationService owns session phase, rules version, participant/venue references, clocks, scoring and outcome receipts; Physics owns positions/velocities/contact events; Inventory owns gear; Economy owns fees and reward reserves; Combat owns health/injury; WildlifeService owns animal/fish records and population; Social owns affinity and motivation. No parallel copies of these truths. Use typed commands StartActivity, ActivityInput, CommitAction, ResolveAction, SubmitCatch, SubmitHarvest, EndActivity and CancelActivity with session ID, expected revision and idempotency key. Event stream ActivityStarted, ActionCommitted, ScoreChanged, TurnChanged, RoundEnded, ActivityInterrupted, ActivityCompleted and RewardSettled; duplicate command cannot replay fees, catches, scores or rewards. Fixed-step physics initial 60 Hz with swept collision and substeps for fast balls; rendering interpolates, never advances physics. Settle thresholds, spin, timing, aim sway, AI errors and geometry are versioned configuration; all unspecified coefficients must receive measured finite authored values before content validation, not random runtime defaults. Default NPC skill 50, ordinary range 25–75; choose explicit easy/hard profiles where available. For pool/golf angular error ±(12−.1×skill) degrees; darts ±(10−.1×skill); power error ±(20−.2×skill) percentage points, seeded once per action and clamped. Other activities use skill to scale reaction, control or timing within authored bounds. AI only observes permitted state.

Save station reservations, participants and mode, rules version, fees/refunds, prize reserves, current phase, active clocks, shot/turn/frame/hole/rally/fall IDs, score and event log, pending physics transforms/velocities/spin, animation commit flags, input-context owner, NPC decisions and random streams, gear custody, catch/harvest claims, wildlife state and replenishment events, personal bests and completion counts. On load revalidate access and participants; resume same committed outcomes or interrupt through normal cleanup. Do not restore stale camera/input owners. Keep historical results with saved rules version. Original models, court/arena/course layouts, props, sound effects, animations and readable contextual HUDs required; placeholder assets acceptable only in DevMap. Include tutorial, practice where specified, competition, results, replay, pause, accessibility and safe exit. Validate every activity in first/third person, at variable frame rates, with input remaps, interrupted transactions, full inventory, offscreen NPCs and reload. All eleven must pass §7.2.10 before release; no substitute menu-only activity or deferred implementation.

<a id="sec-5"></a>
## 5. Front End

Physical interaction and phone behavior are defined in the KLASP and Phone System specifications in Section 4.

<a id="sec-5-1"></a>
### 5.1. Screen Display and HUD

Use an original, readable visual language with compact typography, deliberate transitions and clear feedback. Interface elements can convey time, day, score, money, health, armor, weapons, ammunition, warnings, mission state and map blips. Their visibility follows context; their placement remains predictable. The exact layout below is required.

| Area | Required content and behavior |
|---|---|
| Bottom left | Minimap with orientation, known places, tracked destination, valid route and contextual blips. Remains visible by default. |
| Top right, first row | Six wanted-star positions when relevant; phase and active case identifiers immediately underneath. |
| Below wanted identifiers (or top right when inactive) | Time and day of week; remains visible by default. |
| Beneath time/day | Red health bar with Heart icon adjacent; numerical/accessible equivalent available. |
| Beneath health | Green `$` and current Pocket Cash amount, rendered in green with a Cash label in accessible/expanded mode. |
| Beneath cash | Blue `$` and current Checking amount, rendered in blue with a Checking label in accessible/expanded mode. |
| Immediately right of that stack | Equipped gun-type icon. Display a fist if no gun is equipped, including unarmed/melee selection; contextual item name distinguishes equipped melee/explosive gear. |
| Beside weapon icon | Loaded/reserve ammunition while relevant; hide when no applicable firearm. Show empty/reload feedback clearly. |
| Near health | Armor indicator while equipped, damaged or inspected; stamina/Focus appear only in relevant action states or manual reveal. |
| Below wanted stars | Compact case-specific identifier rows, then ordinary status stack; no overlap with ammunition, money or KLASP. |
| Center | Aim reticle in combat, subtle target/anchor indicator where needed, transient high-priority warnings. |
| Lower right, above task panel | KLASP target label and ordered contextual action prompts with input glyphs, hold progress and relevant unavailable reasons; no duplicate per-object prompt UI. |
| Lower right | One tracked task and compact objective/score panel where the mission requires it. |

Minimap and time/day remain visible during ordinary exploration. Other status elements fade after a working 5 seconds of inactivity. Combat, damage, aiming, weapon changes, transactions, critical health and manual reveal bring back their relevant elements. Critical health and active danger remain visible until resolved; their warning cannot fade simply because a timer elapsed. A configurable **Show HUD** action reveals the full status stack. Cinematics and modal interfaces can hide the world HUD while retaining their own required status presentation.

Money changes display the signed amount and account, then the committed new balance. No speculative increase before transaction success. Savings remains in the finance panel. Current gun icon is derived from equipped state, not the last selected slot. Draw interruption, confiscation, drop and death update it immediately after the corresponding state commit.

<a id="sec-5-2"></a>
### 5.2. Minimap and Warnings

Blips distinguish known shops, contacts, tracked objectives, authorized faction assets and observed threats. Stable contact knowledge does not reveal a dealer's real-time position when the player only knows a usual location. Use a last-known marker where appropriate. Map scene, investigation, containment, active-search and residual-Heat overlays show communicated or reasonably apparent areas with distinct labels/patterns, never hidden officer locations or private evidence. Interiors use a local representation or clear facility layout where available.

Six star positions appear when a relevant known response exists. Use the phase contract in [§4.19.1](#sec-4-19-1): outlined unknown-suspect incident, gray/partially filled developed description, filled white direct enforcement, flashing lost-contact search, and separate red residual Heat. Provide text/icons and reduced-flash alternatives; unknown-suspect stars are explicitly local incident alerts. Current visible tier is separate from recorded custody-routing peak. The Legal panel shows communicated warrants, obligations and known case history. An arrest summary explains grounds, destination and sentence. Do not expose private case reasoning solely to justify the HUD.

Warnings use priority and expiry. Immediate danger/invalid action takes priority over mission advice, then transactions, then ambient notifications. Mission score is shown only for scored activities and is not currency. A directional warning such as **Wrong Way** requires a configured course and persistent wrong-direction detection; Paradiso can prove it in an on-foot course, without implying driving exists. Avoid flashing warnings for a momentary turn. Notification history remains available in the journal.

<a id="sec-5-3"></a>
### 5.3. Inventory, Weapon Selector and Menus

**TAB** opens the attaché-style inventory by default. Left/center contains the player's body grid, equipped bag tabs and any accessible target container. The right-hand panel shows the resident portrait/model, legal name and nickname, health, armor, stamina, injuries, needs, cash/Checking/Savings access status, Social Profile, known legal status, memberships/ranks, employment and equipment slots. Use readable tabs/scrolling for secondary detail rather than compressing every value into tiny text. This is the authoritative character-information entry point.

The attaché screen supports drag/drop, rotate, split, transfer, equip, unequip and hotbar assignment. Context menu commands offer equivalent actions. Keyboard/controller navigation supports selecting a footprint, moving it cell by cell, rotating, confirming or canceling; pointer precision is never mandatory. Explain blocked transfers by capacity, compatibility, permission or state.

Initial input defaults: TAB inventory; 1–5 hotbar; hold Q firearm selector; F direct/primary interact; hold RMB/LT to target or aim; R reload during play / rotate during grid placement; a remappable shoulder-switch action while aiming; separate remappable cover and Focus actions. Input contexts prevent an inventory rotation from reloading or a hotbar press from firing. Preserve inherited controls when compatible and expose binding conflicts. Do not hardcode input keys into gameplay logic.

The held firearm selector shows exactly two sidearm and two longarm slots, including empty slots, ownership/provenance status and ammunition. Stored guns are not selectable. A selection requests a valid draw/swap action; it does not bypass animation state or custody. Hotbar items use their normal action rules. The weapon selector slows the single-player simulation to a working 0.2 scale; releasing/canceling restores the previous valid scale through the common time service. It cannot stack with Focus; opening it suspends Focus consumption/effect until selection ends.

<a id="sec-5-3-1"></a>
#### 5.3.1. Firearm selector drop and recovery

While holding the weapon selector, hover or keyboard/controller-select a carried gun and press G (remappable Drop action). This input belongs to selector context and cannot also throw a prop, fire, or drop a second item. Validate selected instance, safe action state, custody, ownership/location and a reachable world placement. Draw a stowed weapon using its model-specific transition before the drop animation; already held weapons use the direct drop animation. On the animation commit, transfer the same instance to the world with its actual ammunition, modifications and condition, clear its slot and equipped state, and update HUD. Cancel before commit preserves ownership and location; after commit no second drop. Owned registered dropped guns produce a known last-drop map/minimap marker tied to the instance; never provide live tracking of a hidden holder.

Opening the authorized registered weapons locker reconciles eligible dropped guns: if the same owned instance is still unclaimed in the world, unreserved, undestroyed, not seized and not held by another resident, atomically transfer it into that locker or its registered reclaim overflow. Remove its world representation and marker on commit. Never destroy the item and create a replacement. Stolen, seized, destroyed or already-held guns cannot be remotely recalled. A stale marker is removed or labeled last known according to player knowledge; the locker reports unavailable without exposing private holder details. A race with pickup or seizure is resolved by item revision; exactly one transfer wins. Death return rules remain subject to canonical custody/provenance and must not duplicate an already recalled item. No map-specific position logic.

<a id="sec-5-4"></a>
### 5.4. Time and Interaction

Ordinary TAB inventory, phone/journal, wardrobe, ATM, security panel/recorder, store preparation/confirmation and pause menu are modal and pause simulation and sentence service. Live phone camera and connected calls are explicit world-active exceptions under [§4.15.5](#sec-4-15-5). UI animation can continue. A menu can be opened only in its allowed context; pausing does not permit transfers to distant containers, changing clothes in combat or evading a committed damage/action event. Item use/equipping during combat queues a validated action for resume; clothing changes are rejected until safe. Closing a menu does not grant invulnerability or clear pursuit.

Buying/selling and custody kitchen/laundry **active minigame stages** run normal world simulation. Sports and outdoor activity input, camera and timer ownership follow [§4.22](#sec-4-22); active play is world-live, ordinary pause freezes it, and hunting retains the stated ordinary combat context. Gambling sessions and decision panels remain world-active under [§4.21.3](#sec-4-21-3); ordinary pause retains its existing policy. Their preparation/result/confirmation panels pause it. If an attack, custody change, range loss or access revocation occurs while the challenge runs, interrupt the challenge before any uncommitted transfer. Cinematic mission staging uses an explicit time policy and cannot silently generate wages or sentence credit. Never run both paused and background copies of the world.

KLASP is the sole contextual dispatcher for NPCs, doors, shops, containers, beds, jobs, treatment, arrest and workstation interactions ([§4.13](#sec-4-13)). Validate range, line of interaction, access, current state and permissions on execution, not just when showing the prompt. Major purchases, faction acceptance and consequential transfers require explicit confirmation naming the result. No global job/faction switch, remote ATM transfer or teleport button.

<a id="sec-5-5"></a>
### 5.5. Phone, Journal and Accessibility

Provide Contacts, Opportunities, Map, Finances, Character, Legal, Market, Missions and authorized Duty/Organization views. Finances includes [§4.6.5](#sec-4-6-5) receipts and [§4.6.6](#sec-4-6-6) balances, net worth, goals, statistics and obligations. Monetary actions are available only through valid ATM, teller or authorized payment interactions; goal metadata and read-only reporting are available in the journal. Organization views show only known/authorized data and require the appropriate interaction context to issue supported orders. Contact lists do not expose undiscovered residents. Messaging uses persistent threads and authored notifications/replies in Paradiso ([§4.15](#sec-4-15)); a full social-media simulation is later work. These panels are grouped within the six phone apps, and essential journal access remains independent of device ownership.

Provide scalable text, contrast options, subtitles for essential dialogue, reduced camera shake, remappable inputs, aim assistance configuration, hold/toggle alternatives, clear focus navigation and high-contrast grid placement. Never rely on red/green/blue alone: use account labels, icons, shapes and text. Adjustable challenge timing or untimed access must preserve transaction validation and avoid profit advantages. Manual HUD visibility settings can override default fading without changing information access.

Use shared panel, prompt, tooltip, notification and input primitives. The attaché inventory, weapon modification GUI and two trading minigames have distinct layouts because they perform different tasks; they share authoritative services and reusable controls. Sports and outdoor activities require their distinct functional aiming, timing, scoring, camera, tutorial and result interfaces under [§4.22](#sec-4-22). Functional presentation is a Paradiso requirement. Final decorative art and elaborate transitions are later polish, except the two finished authentic Casino and Street gambling GUI versions explicitly required in [§4.21.3](#sec-4-21-3).

<a id="sec-6"></a>
## 6. Technical Specification

<a id="sec-6-1"></a>
### 6.1. Target and Development System

<a id="sec-6-1-1"></a>
#### 6.1.1. System boundary

DarkProject runs on the independent Astratto engine. Game-specific economy, relationship, law, property, factions, KLASP and authority rules reside in DarkProject, while generic rendering, input, physics, navigation, animation, streaming and persistence are engine capabilities. Compatible shared assets and modules use the same identity, rig and state contracts. ProjectRPG is not a runtime prerequisite.

<a id="sec-6-1-2"></a>
#### 6.1.2. Logical project boundary

Use the following logical layout as an integration guide. Preserve existing engine conventions where possible.

```text
Astratto/                  # Independent engine repository or module
  Native core              # Existing engine implementation
  Java integration
  Engine resources
  Build, diagnostics, engine tests

ProjectRPG/                # Existing game; retained independently
  Game logic and content
  Original assets and scenarios

DarkProject/               # New game; pins a compatible Astratto revision
  Game systems and rules   # Economy, factions, jobs, property, social life, law
  Game data and configs
  Imported/adapted assets  # Models, animations, textures, interiors
  Island world data
  Game tests and tooling
```

Dependency direction: **DarkProject → Astratto** and **ProjectRPG → Astratto**. No reverse dependency from Astratto to either game. Shared game-neutral libraries are permitted when extracting them is demonstrably safer than copying, but should not become a second engine or force unrelated source restructuring. Prefer consuming the exact initial Astratto revision and recording any subsequent approved patches.

<a id="sec-6-1-3"></a>
#### 6.1.3. Reuse map and adaptation targets

The following shared capabilities support the game systems.

| Source candidate | DarkProject use | Expected adaptation |
|---|---|---|
| Complete Astratto engine | Rendering, runtime and existing generic facilities | Preserve; fix or extend only where justified |
| Character creator and appearance pipeline | Resident creation, wardrobe and services | Preserve resident initialization, data, rigs and serialization; replace creation UI with three name fields; adapt all resident models to shared slot-driven rendering |
| Movement, cameras and interaction | Walking, first/third person, KLASP targeting and action dispatch | Retain compatible engine primitives; replace duplicate NPC/object prompt and input paths with KLASP adapters |
| Interior and exterior systems | All buildings and facilities ([§4.20](#sec-4-20)) | Modern templates, stable placement/portal IDs, persistent ownership, zones and access |
| Models and rigs | Residents, clothes, props, furnishings, weapons and world geometry | Retarget/relabel where needed; replace fantasy stand-ins with finished modern content  |
| Animations and physical reactions | Locomotion, gestures, work, combat, downed reactions | Preserve skeleton compatibility; adapt interaction contexts |
| Textures and materials | World environment, clothing and props | Reuse suitable textures; recontextualize color/material assignments; use the specified finished material style |
| Inventory, ownership and storage | Physical goods, lockers, equipment and stash bags | Add explicit provenance, capacity rules, custody and transactional transfers |
| NPC schedules and AI | Work, needs, shopping, social life and duties | Modern employment and faction schedules, goals, affordability and knowledge checks |
| Jobs and commerce | Hiring, wages, inventory, sales and imports | NPC-driven eligibility, real funded transactions and account routing |
| Property | Leases, furnishings and shared access | Residential/commercial agreements and eviction/reclaim rules |
| Law and conflict | Crime, police, evidence and defeat | Validate available code; extend with case-based authority, sentences, custody, Social Profile and hospital policy |
| Persistence and diagnostics | Saves, reset scenarios, inspectors and invariants | Preserve formats/interfaces where feasible; add DarkProject schema and integration tests |

<a id="sec-6-1-4"></a>
#### 6.1.4. Runtime compatibility

Use one compatible Astratto runtime and shared resident initialization, rig, animation, interior and persistence interfaces. Game data must resolve all referenced assets, IDs and capabilities before world loading. No alternate engine or parallel gameplay state.

<a id="sec-6-2"></a>
### 6.2. Simulation and Data Storage

Use the existing ProjectRPG/Astratto infrastructure where suitable. These are required logical contracts, not mandated class or database names. One service owns each piece of authoritative state; other systems read projections and submit commands.

| Contract | Minimum behavior |
|---|---|
| Identity | Stable IDs for residents, factions, memberships, agreements, properties, items, containers, accounts, cases, tasks and events. |
| Ownership and access | Separate legal owner, current holder/location, access rights and evidence custody. Each item has exactly one current location. |
| Transactions | Validate funds, stock, capacity, permissions, revisions and request identity before all-or-nothing commit. |
| Time | One world clock plus explicitly derived gameplay timing domains. No independent dealer, faction or legal world clocks. |
| Knowledge | Separate private facts, observations, reports, beliefs, confirmed legal identity and communicated reputation. |
| Authority | Membership, rank, qualification, duty, scope, relationship and resources are separate validated inputs. |
| Scheduling | NPC work, purchases, imports, faction operations and mission reservations use the same task/clock infrastructure. |
| Recovery | A linked recovery/booking transaction determines destination, fees, item disposition and custody exactly once. |
| Serialization | Save authoritative records, event/command deduplication, random state and ongoing interactions at supported boundaries. |
| Personality | Stable catalog/reference IDs, seeded/authored baseline, bounded motivations and adaptation, scoped observations, feasible decision selection and equivalent task outcomes across simulation modes. |
| Diagnostics | Inspect tasks, inventory locations, money, evidence, authority, action states, clock progression and recovery reasons. |

<a id="sec-6-2-1"></a>
#### 6.2.1. Timing domains

Initial world rate: one in-game day is exactly 96 active real minutes at normal speed. Pause and offline time freeze the world. Normal sleep advances world time through an event-aware scheduler, processing due events in deterministic order. Do not apply one large time delta that skips wages, eviction, mission expiration or stock transfers.

| Timing domain | Use | Pause / fast-forward policy |
|---|---|---|
| World simulation time | Schedules, leases, market quotes, reputation decay and operations | Frozen on pause/offline; advances through validated sleep batches. |
| Action simulation time | Movement, firing, projectile travel, animation, physics and ability simulation | Follows world gameplay time scaling; no advancement in modal pause. |
| Active custody seconds | Sentence service | Unscaled active gameplay seconds while incarcerated; no offline, modal, cinematic or sleep credit except explicit jail credit. |
| Interface time | Fades and visual transitions | May animate while paused; cannot resolve world actions or sentences. |

Focus changes the action/world gameplay time scale through one controlled interface; aiming input and UI remain responsive. Do not advance a second normal-speed world behind the slowed one. Focus consumption uses unscaled active ability seconds; regeneration uses active normal gameplay seconds under [§4.18.10](#sec-4-18-10). Sentence credit never depends on manipulating the Focus scale.

<a id="sec-6-2-1-1"></a>
##### 6.2.1.1. Clock authority, social dilation and scheduled batches

At scale 1, 5,760 real seconds equal one world day: one real second advances 15 world seconds; one world hour takes four real minutes. Keep accumulated world ticks and fractional conversion remainder in integer/rational form. Initial epoch remains Monday 00:00. All schedules, weather, payroll, billing, appointments, arrival windows, faction operations and narrative cooldowns query this service. An Adversary simulation turn is a due-event processing batch with an event serial, never an independent calendar. Mission completion or defeat can request immediate reevaluation but cannot add elapsed time, create another hourly operation slot or mature a cooldown.

Time-policy precedence is modal pause (0), validated cinematic policy, firearm selector (.20), Combat Focus (.35), social-hub dilation (.75), ordinary play (1). Only the highest eligible policy owns the scale; never multiply scales. A cinematic definition must specify paused or live scale, with no sentence credit; a live presentation uses ordinary simulation effects at its declared scale and cannot invent completed work. Suspending Focus under a higher policy suspends its consumption/effect. On policy release, reevaluate current eligibility rather than restoring a stale numerical stack. UI and aiming use interface/unscaled input time. Custody follows its own existing unscaled active-service rule and explicit jail-sleep exception.

Social-hub dilation activates after two action seconds in a tagged social hub with at least six nearby scheduled social participants within 20 meters, while the player is not in danger, pursuit, custody, paid work, a timed challenge, a live call/camera session or a mission with a fixed time policy. It releases after leaving the hub or five action seconds without qualifying social density; a critical incompatible state releases it immediately. This is globally applied to the single authoritative simulation, even though proximity selects it. NPCs elsewhere, weather, rents and appointments slow consistently. Present a subtle clock-state indicator. The feature uses no player ability meter and cannot be farmed for wages, recovery or cooldowns; all simulation progress derives from scaled action/world ticks.

Normal-equivalent active minutes are accumulated action-simulation seconds divided by 60, excluding pause and offline time. Needs, earned work and active regeneration that reference normal-equivalent time use this measure; at .75 scale a 25.6-minute shift takes about 34.13 real minutes if uninterrupted. Focus resource consumption and custody seconds retain their explicitly unscaled domains. Sleep uses chronological event-aware world advancement; it can advance other residents' actual scheduled work but never pay the sleeping player for absent work. Player needs accrue by world-equivalent duration while sleeping alongside explicit sleep recovery. Active combat/challenges and incompatible reservations block sleep. Do not fast-forward projectiles, trade input or a physical chase with one large delta.

At a shared timestamp process already committed deaths/departures/arrivals and ownership changes first; then due obligations, payroll and legal transitions; then scheduled intake and task completion; then world operations and narrative evaluation. Preserve the existing Sunday death/departure-before-intake rule. Within a category use stable event IDs, snapshots and revision validation. Chronological catch-up processes every crossed boundary once. Loading restores the saved world tick, pending draws and event receipts; real-world offline elapsed time contributes zero.

<a id="sec-6-2-2"></a>
#### 6.2.2. Required save state

Save resident identity and appearance, base grooming/tattoos, canonical item/container records, grid placement/orientation, stack lots, equipment, bag contents, hotbar references, gun attachments/upgrades/finish/ammunition, wardrobe presets, currency lots, bank reserves, cash locations and lineage, all money ledgers and bank balances, Checking and Savings opening status/receipts, goal metadata, finance statistics/reversal refs, business commitments/reserves/equity records, appraisal quotes, fee, rent and itemized Bills obligations and schedules, income milestones, titles/leases/access/furnishings, safehouse preference, pet ID/ownership/home/hunger/bond and feeding receipts, needs/injuries, directional affinity/familiarity, preferences, relationship statuses and agreements, chemistry inputs, conversation context, grievance and memory references, gossip lineage, circles, favors, social plans, aspirations, recreation session state and records, sports station/gear reservations, wildlife populations and catch/harvest claims under §4.22, knowledge, Social Profile, memberships/ranks/reputation, employment and qualifications, orders and reserved resources, faction assets/relations/territory/control events, world schedules, mission reservations/objectives/reward claims, crimes/evidence/identity links and source lineage, reports, suspect descriptions and independent associate links, investigation tasks, perimeter geometry/state, dispatch assignments, authorized knowledge and relevant officer observation memory, contact history, pursuit and peak tiers, warrants/obligations, identification and regional Heat/notoriety, custody/sentences/work credit, work-session state and statistics, institutional service resources, manipulable prop state and disposal receipts, recovery transitions, dealer state/quotes/market events/cost basis, trading statistics, Focus unlock/meter, random generator state and schema version.

Persist tax policy/version, assessments and settlement/reversal references, earned wage segments and membership eligibility snapshots, gross/net claims and cumulative withholding, government and departmental account references, appropriations, reserves, budget commitments, Union agreements/contributions, labor disputes, collective-action consent and affected shifts. Rebuild derived balances from authoritative ledger/account state; preserve receipts, visibility and settlement IDs.

Persist building/facility/zone identities, operational state, ownership/access references, security device state, local recordings, alert delivery and related task/command revisions under [§4.20.5](#sec-4-20-5).

Persist phone device/item references, active device, device-local preferences and embedded photo payloads, resident contacts, messages, calls, notification read states, capture/grant IDs and communication events under [§4.15](#sec-4-15). No loose image files or GPU handles are saved.

Persist Personality System catalog/generator versions, selected definition and resolved seeded modifiers, authored overrides, learned offsets and adaptation receipts, motivation baselines/values/directed keys and timing, continuing source/entry receipts, social encounter state/cooldowns, observation/memory references, current/suspended objective and decision serial/draw, activity reservations and schedule handoff revision. Rebuild transient importance, descriptors, perception caches and presentation from authoritative records. Preserve identified relationship/knowledge references without copying the underlying records ([§4.10](#sec-4-10)).

Persist each resident’s combat profile, generator/catalog versions, seeded discipline values, competencies, learned techniques, tactical preferences, training history and experience receipts. Persist health, stamina, balance, injuries and active melee actions/paired interaction reservations at a consistent snapshot or use a bounded stable save boundary; reconstruct derived animation eligibility without rerolling profiles.

Persist committed KLASP session IDs, reservations and outcomes; rebuild transient candidates, focus, prompts and camera state on load, cancel uncommitted holds without effect. Persist weapon/action state at a stable boundary or record enough state to restore it without firing, healing or refilling ammunition. Manual saves are disabled during an active trade challenge or multi-character synchronized action; autosave waits for the next stable boundary. Loading a valid checkpoint cancels any uncommitted challenge/hold and releases its reservations without transferring goods or money; the saved negotiation budget, quote IDs and already committed outcomes remain intact. This must not disable normal saving in prison or after a transaction.

Persist Government positions, scoped delegations, election candidates/objective results/elector snapshots/ballot IDs and appointment receipt; Military service membership, 50 post IDs and occupancy history, qualifications/readiness, duty and equipment assignments, death/departure events, calendar epoch, Sunday intake reservation/arrival/funding receipts and last processed boundary. Persist six-star EmergencyAuthorization, Military allocation/recall and police handoff IDs. Rebuild read-only headcounts and UI from canonical records; no independent roster counter.

Persist all gambling records in [§4.21.15](#sec-4-21-15), including active rounds, hidden/public state, RNG cursors, reservations, liabilities, claims, tickets and draw boundaries. Both GUI versions reconstruct from the same saved state; no reveal animation is authoritative.

<a id="sec-6-2-3"></a>
#### 6.2.3. Invariants

Pocket Cash is recomputed from canonical accessible carried currency lots and remains $0–$10,000; no independent mutable cash counter exists. Account values never become negative. Explicit imports, grants, fees and losses reconcile to ledger sources/sinks. Savings is protected and never pays directly; no Checking progression cap; opened Savings stays open at zero and only a staffed teller may transfer it back into Checking. Purpose determines allowed tender, and an unpaid fee remains linked to its single assessment event. Net worth and statistical projections never become writable balances. One resident may have several compatible memberships but no incompatible pair or prohibited dual executive authority. Exactly four joinable formal faction definitions (20 faction tiers) and one Military service definition (five service tiers) exist. Military service is mutually exclusive with every formal faction; at most 50 occupied authorized Military posts including the player, at most 35 concurrent Military emergency allocations island-wide, and at least 15 retained at full strength. Sunday intake cannot duplicate arrivals or revive casualties. Every eligible Union wage adjustment and tax assessment reconciles to the funded gross or taxable subtotal and actual committed postings. Tax collection/appropriation never creates money; only declared external funding can add public money. Budget commitments cannot exceed available appropriated resources or consume protected reserves for discretionary purposes. Collective actions affect only consented valid schedules. Authority is never inferred from a cosmetic uniform. One active safehouse maximum. One pet ownership record per pet, at most one active owned pet per resident; feeding consumes one item and credits bond at most once per world day. Four firearms maximum with the two-plus-two family limit. No carried bag bypass. One active phone maximum and ten committed photographs per device; every photo is embedded in its owning device’s save record. Every item exists once; each grid footprint is inside bounds and nonoverlapping. Hotbar and outfit entries are references, not extra items. Rendered equipment matches committed slots. Every world operation and mission reward settles once. Known information does not expose private simulation facts. Custody and death cannot reset cases or repeat charges. Pause/offline time cannot earn wages, serve sentences or restock stores. Every NPC has one stable personality assignment and one runtime motivation bank; every observed pulse, adaptation and weighted selection resolves once per applicable ID. No motivation slot, private descriptor or personality score grants authority, changes ownership or creates evidence; loaded/offscreen execution has one task owner.

Every resident has one persistent combat profile; no camera, equipment, employment or streaming transition regenerates it. Each resolved melee contact and training receipt commits once; paired reservations release together on invalidation.

Gambling stakes, chip liabilities, jackpots and prizes reconcile to actual funded reservations; no duplicate settlement, hidden-card disclosure, fabricated patron or GUI-specific game state is allowed.

Save related state together at transaction boundaries. If a command fails midway, roll back or recover the whole transaction before gameplay resumes. Logs and assertions must expose invalid state; silent resets, recreated goods and balance correction are unacceptable.

<a id="sec-6-3"></a>
### 6.3. Shared Engineering Contracts

This section converts cross-system intent into implementation boundaries. Field names are illustrative. Map them to audited source structures without duplicating ownership. All configuration assets require schema validation before a scenario loads. Invalid references, incompatible rank ladders, unbounded prices or overlapping equipment rules should fail with clear diagnostics.

<a id="sec-6-3-1"></a>
#### 6.3.1. Authoritative state ownership

| Domain/service | Owns | Does not own |
|---|---|---|
| Resident/Identity | Resident ID, legal name, nickname, base body/identity attributes and personality reference | Inventory copies, faction rank copies or duplicate temperament state |
| Personality | Shared definitions, resolved individual modifiers, motivation bank, social encounter state, adaptation receipts, memory/knowledge references, decision intent and trace | Authoritative needs/relationships/observations, legal evidence, task execution ownership, damage, money or authority |
| Resident Life / Relationships / Knowledge | Needs, directional bonds, observation and belief provenance, known identity | Duplicate motivation values, private-fact leakage or legal adjudication |
| Inventory | Item instances/stacks/lots including currency, container placement, equipment and containment | Bank balances, legal verdicts |
| KLASP | Interaction definitions, candidate/focused target selection, resolved prompt bindings, interaction sessions and request dispatch | Item ownership, money, damage, NPC decisions or legal authority |
| Economy/Transactions | Bank accounts, Savings opening, obligations, goals, financial ledger, finance projections, business reserves and currency settlement orchestration; read-only Pocket Cash projection from Inventory | Independent cash balances, UI-selected speculative balances |
| Gambling | Game rules, stations, sessions, rounds, RNG, private/public projections, wager and settlement references | Money, chip/ticket item ownership, business permissions, legal findings or duplicated NPC state |
| Employment | Agreements, qualifications, shifts, earned wage segments, eligibility snapshots, gross wage claims and labor agreements/disputes | Exclusive occupational identity or independent balances |
| Fiscal policy / public budgets | Tax eligibility/rates, assessment references, allocation policy, appropriation/commitment authorizations and reserve rules | Separate money balances, legal guilt or direct inventory mutations; Economy/Transactions commits all postings |
| Factions and Military service | Typed memberships, ranks, approval, compatibility, organizational permissions/assets, city/sheriff agency posts, NPC succession, Government office/election records, Military posts and Union representation/collective-action authorization/consent | Private NPC property or global crime truth |
| Tasks/Schedules | Orders, NPC task ownership, resource reservations, work stages | Extra inventory or salary sources |
| Law | Incidents, evidence, cases, identity links, authorized response peaks, warrants and obligations | Social Profile or private faction approval |
| Dispatch | Unit assignments, city/county jurisdiction handoffs, pursuit/search state, five-star Sheriff and six-star Military allocation/recall and bounded response resources | Invented legal grounds |
| Custody/Recovery | Facility, sentence service/credit, booking/recovery plans | Duplicate money/item copies |
| CustodyWork | Session lifecycle, validated arcade actions, grades, scores, work completion and personal records | Direct sentence, money, inventory or world-prop mutation |
| WorldObject | Eligible prop identity, hand/world/airborne location, physics state and disposal receipts | Personal inventory grants or sentence credit |
| Combat | Validated actions, damage resolution, combat resources and persistent combat profiles | Independent gear ownership or duplicate personality/relationship state |
| World operations | Scheduled faction/service operations, NPC succession scheduling, capacity-checked Sunday intake and local-control outcomes | Parallel offscreen economy |
| Time | Canonical world/action progression, time-policy precedence and ordered due-event batches | Independent adversary calendar or offline progress |
| Weather | Regional state/season, transition and wetness aggregates | Damage, money, legal truth or rendering-owned gameplay state |
| PopulationAdmission | Island capacity, admitted/departed lifecycle refs and arrival reservations | Duplicate identity, automatic affiliation or free property |
| Adversary / Narrative | Eligibility, significance, historical indexes, scenario selection and pacing | Survival, rank, memories, relationships or private knowledge copies |
| Personal crews | Voluntary agreements, leadership-stage receipts and personal assignment caps | Faction membership, wages, inventory or legal authority |
| Missions | Objectives, reservations, authored outcomes and reward claims | Untracked rewards or universal time reset |
| Phone/Communication | Device preferences, photo payloads, contacts, message threads, call and notification state | Item ownership, balances, cases, ranks or private world facts |
| Buildings/Security | Facility/zone and service state, device condition, local recordings and scoped alert delivery | Property titles, acquired legal evidence, item or money copies |
| UI/Feedback | Read models, input requests and presentation state | Direct gameplay mutation |

<a id="sec-6-3-2"></a>
#### 6.3.2. Minimum records

| Record | Minimum fields |
|---|---|
| PersonalityDefinition | personalityId, catalogVersion, temperament/bravery/combat/eventFear/continuous/flee/social/life/presentation refs, authored overrides and provenance. |
| ResidentCombatProfile | residentId, generator/catalog version, seed, discipline values, competency values, learned technique refs, training/experience receipts, tactical preferences, authored overrides, revision. |
| MeleeActionDefinition / InteractionState | action ID, compatible equipment/rig/style/state, competency requirements, phase/contact markers, costs, transition and correction bounds; participant IDs, reservations, shared anchors, phase, contact receipts, interruption state and revision. |
| TemperamentDefinition | temperamentId, flee/fight dispositions, display name, preferred objective, utility bias. |
| PetState | petId, ownerId, homeUnitId, hunger, bond, lastFeedingDay, task/feeding/ownership receipt IDs, revision. |
| ResidentPersonality | residentId, definitionId, generatorVersion, seed, resolved modifiers, authored overrides, learned offsets and adaptation receipt refs, revision. |
| MotivationDefinition / Runtime | slotId, enabled/type/alerted flags, baseline/init range, decay rates and delays, directed subject key, current state, last significant stimulus/update times. |
| FearResponseDefinition / Episode | curve bands/impact, priority, min/max, entry increment, rate/distance parameters, source observation, entry receipt, expiry and controller selection. |
| SocialEncounter | participant IDs, stage, directed state refs, exposure, last exchange, cooldown, observation and pending response refs. |
| PersonalityMemory / Adaptation | residentId, observation/outcome refs, importance, valence, retention, learned delta, source receipt, definition transition if authored. |
| ResidentDecision | residentId, serial, context revision, eligible objective/variant, draw receipt, reason, current/suspended task refs, execution-owner revision. |
| ScheduleDefinition / ActivityAnchor | schedule/pack ID, resident or archetype, time window, task/affordance, location/access, capacity, duration, fallback/resume, task reservation ref. |
| Membership | membershipId, residentId, organizationKind (formal faction or Military service), organizationId, tier 1–5, lifecycle state, joinedAt, milestone/performance references, sanctions. |
| EmploymentAgreement | agreementId, employerId, residentId, pay route/rate, schedule, qualifications, permitted duties, restrictions, status. |
| PermissionContext | actor, membership/agreement, requested action, target, scope, duty, qualification, resource budget, case/consent if applicable. |
| ItemLocation | itemId, one location kind: grid/currency pocket/equipment/world/evidence/loss sink, container or resident/slot, cell/orientation if applicable, revision. |
| Container | containerId, owner/access policy, dimensions, category filter, parent item if bag, revision. |
| TransferRequest | requestId, item/lot IDs, quantity, source/destination refs and revisions, placement, reason, authority context. |
| CurrencyLot | itemId, integer value, currency definition, owner/holder, location, provenance and lineage, revision. |
| KLASPActionDefinition | actionId, activation policy, semantic input slot, trigger, range/visibility, conditions, priority, executor, time/animation/confirmation policy. |
| KLASPSession | sessionId, actorId, targetId/anchorId, actionId, context and target revisions, reservations, lifecycle, commitId. |
| TransactionRecord | transactionId/requestId, parties, money postings, item movements, source/sink reasons, revisions, outcome and event IDs. |
| BankAccount / SavingsOpening | resident/entity ID, account ID/type, integer balance, opened flag, opening event/receipt, revision; never persist a gameplay Checking cap. |
| FinancialObligation | obligation ID, debtor/creditor, kind, source event, assessed/settled/outstanding integer amounts, due/grace times, state, settlement receipts and revision. |
| PaymentPolicy | policy version, economic purpose, allowed methods, required service context, tax class, refund route. |
| BusinessFinance | entity ID, till/bank refs, ownership shares, commitment IDs, reserves, capital contributions, realized profit and distribution receipts; gambling liability/exposure refs where applicable. |
| Gambling records | GameDefinition, Venue, Station, Session, Round, Wager, ChipLot, JackpotPool, LotteryDraw/Ticket and settlement/AI references as specified in [§4.21.15](#sec-4-21-15). |
| PropertyCostSchedule | title/lease ref, responsible party, service recipient, type, interval, amount, next due time, last assessment and revision. |
| SavingsGoal | goal ID, resident ID, name, target, priority, target revision, creation time, completion receipt; no separate balance. |
| AppraisalQuote | quote ID, item/definition, reference value, condition, offer/resale value, buyer budget, expiry and commit ref. |
| FinanceProjection | owner, as-of ledger revision, derived balances/claims/liabilities, net worth components, category totals, reversal lineage; recomputable, never authoritative money. |
| TaxPolicy | policyId/version, effective boundary, canonical rates, eligible/exempt transaction classes, rounding and purpose-based payment routing. |
| TaxAssessment | assessmentId, policyVersion, source transaction/earned-segment ID, taxable amount, cumulative gross settled, tax amount, posting/reversal IDs, visibility scope. |
| GovernmentTreasury | treasuryId, authoritative account/collection container refs, allocation policy, protected reserve and authorized administrators. |
| BudgetAllocation | allocationId, source account, department, purpose, amount, authority, transaction/appropriation ID and effective time. |
| DepartmentBudget | departmentId, account refs, purpose limits, protected reserve, active commitment refs; available/reserved/committed projections from authoritative records. |
| UnionAgreement | agreementId, employer/job eligibility, effective boundary, canonical wage modifier, membership snapshot rules, funded contribution terms and consent. |
| LaborDispute | disputeId, worker/employer IDs, affected agreement/claim refs, authorized representative, known facts, state, settlement and consent refs. |
| CollectiveAction | actionId, issuing membership, consented participant IDs, affected shift/task refs, duration, status and resolution. |
| LegalIncident | incidentId, private facts, observations, suspect links, qualifying offense, authorized current/peak tier, phase, contact history, case refs, resolution state. |
| CrimeReport | reportId, incidentId, source, observed/reported times, observed attributes, confidence, lineage, visibility scope. |
| EvidenceRecord | evidenceId, incidentId, source/lineage, attribute snapshot, confidence, reliability, custody ref if physical, status, relevance/expiry, candidate links. |
| SuspectProfile | suspectId (may be anonymous), optional confirmed residentId, evidence/incident/associate refs, identity/association/location confidence, authorized observation history. |
| AssociateLink | linkId, incidentId, subject/candidate refs, observed relationship, participation evidence refs, confidence, status. |
| OfficerAwareness | officerId, candidate/incident refs, authorized knowledge revision, observation history, awareness state, confidence, contact flag. |
| InvestigationTask | taskId, incidentId, type, area/evidence refs, assigned unit, priority, progress, expiry, outcome. |
| PolicePerimeter | perimeterId, incidentId, district, type, geometry/sector refs, observation refs, unit assignments, access policy, status, expiry, revision. |
| DispatchAssignment | assignmentId, incidentId, unitId, role/task, authority, priority, timing, status. |
| RegionalHeatState | districtId, incident refs, bounded Heat, awareness modifiers, last update, decay policy. |
| BookingSnapshot | arrestId, residentId, qualifying unresolved cases, peak tier, outstanding obligations, facility, committed financial/item plan. |
| Sentence | sentenceId, case/offense refs, initial/served/credited/remaining seconds, facility policy, lifecycle and credit event IDs. |
| CustodyWorkProfile | profileId/version, facility type, station/zone/bin anchors, activity parameters, scoring rules, resource and animation references. |
| CustodyWorkSession | sessionId, resident/custody/facility/profile IDs, activity, assisted flag, seed/RNG, state, active elapsed, start service baseline, timer and per-stage state, reservation IDs, score/counts/streak, revision, command sequence, terminal outcome and credit receipt. |
| KitchenTicket | ticketId, sessionId, required ingredients, tray selections, portion reservation, creation/deadline times, state and serve outcome ID. |
| LaundryBatch | batchId, garment IDs/category, machine/basket/folding location, cycle deadline, per-garment fold steps, state and dispatch receipt. |
| ManipulableProp | propId, definition, owner, state, world pose/velocity or hand ref, last valid pose, reservation/release ID, assignment ref and revision. |
| CleaningAssignment | sessionId, zone IDs, reserved prop IDs, bin ID/capacity reservation, disposed IDs, release outcomes, score and elapsed time. |
| DisposalReceipt | disposalId, prop/bin/session refs, release ID, method, distance snapshot, commit time, credited assignment and occupancy delta. |
| WorkCredit | creditId derived from sessionId, facility/custody IDs, grade, requested/actual seconds, allocation by sentence ID, settlement event and revision. |
| CustodyWorkStats | resident, facility/activity/config/assisted key, attempts/outcomes, best score/grade/streak/duration, cumulative workload/errors/score/time/credit, applied session IDs. |
| RecoveryPlan | recoveryId, cause/context snapshot, destination, linked arrest if any, ordered fees and item dispositions, stage/status. |
| FactionOrder | orderId, issuing membership, recipient, task, resource reservations, target, priority, cancellation and outcome. |
| MissionState | missionId/instanceId, objective progress, reserved actor/location IDs, committed outcome/reward IDs, failure and retry state. |
| TradeSession | sessionId, participants, quote IDs, challenge seed/budget/timer, reserved quantities/funds, accepted offer, expiry and commit ID. |
| DamageEvent | eventId, attackId, source/target, damage type/magnitude, hit position/direction/region, penetration and reaction data. |

Use integer whole dollars and integer item quantities. Store normalized timing values in an engine-supported deterministic representation; do not accumulate UI frame deltas into persistent money or sentences. IDs must remain stable across streaming and reload. Never use a displayed name as an identifier.

Additional records: Department/Station (roster, jurisdiction, uniform variants); SWATTeam / Regional Tactical Team (up to eight dual-role tactical-qualified residents drawn from city rosters, one Tactical Commander, deployed as a five-person squad, readiness, objective); MedicalCall/TreatmentSession (patient, source, assignment, supplies, payment, commit); FoodConsumption (item/portion IDs, remaining progress, completion ID); ActiveFoodBuff (channel, magnitude, simulation expiry, source commit). Persist department staffing, assignments, till currency lots, food progress and buff timers in the existing save graph. Domain services own mutations; KLASP only dispatches.

Government and Military records (all stable IDs and revisions): PublicOfficePosition (rank, incumbent, delegated scope, vacancy/appointment); ExecutiveDelegation (issuer, recipient, purpose, expiry, revocation); PresidentialElection (candidate IDs, qualification snapshots, objective results, elector snapshots, ballots, result, appointment receipt, retry due); MilitaryServiceMembership (resident, rank, post, status, qualification, approval, employment); MilitaryPost (authorized rank, occupant, readiness projection, vacancy reason/event); SundayIntake (world-week index, boundary, reserved post IDs, arrival IDs, funding/equipment receipts, commit status); EmergencyAuthorization (case/incident, qualifying tier, policy, state, issue/recall IDs); MilitaryAllocation (authorization, resident, task, reservation, availability, handoff/recall). Fiscal policy owns authorizations, Economy owns money, service membership/positions live in shared organization service with type discriminator, Law owns qualifying evidence and tier, Dispatch owns allocations, and World Operations owns scheduled arrival processing. UI and Missions request these services, never mutate their records independently.

Patrol, population, case and presentation records (stable IDs and revisions): PatrolAssignment (resident, duty, zone, qualification, schedule, objective, status); AmbientAdmission (resident, category, seed, grant receipt, entry/exit, pin reasons, lifecycle); CaseOffenderClosure (case, offender branch, closure time, tombstone, anonymous outcome); IdentifierProjection (case, authorized channel, source refs, match state, revision; derived only); BuildingEncounter (authorization, team, building, objective refs, room states, status); GasEffect (item expenditure, volume ID, start/expiry, fictional modifiers); CustodyPresence (resident, physical state, facility, sentence refs, escape/recapture event); DeathPresentation (recovery event, committed lethal state, stage, elapsed presentation time); DroppedWeaponMarker (instance, owner, registered locker, last known placement, status); DestructionState (object, collision/nav variant, state, revision). Mask and facial hair definitions extend the existing equipment and appearance records. These records must be included in the save state, with transient render/navigation handles rebuilt from canonical IDs. Preserve event provenance and prevent new records from duplicating existing ledger/item/actor authority.

<a id="sec-6-3-2-1"></a>
##### 6.3.2.1. Social and property records

RelationshipEdge: observerId, subjectId, affinity, familiarity, lastMeaningfulContact, labels, outcomeDedup, memoryRefs. PreferenceProfile: residentId, seed/version, topic/lifestyle/value scores, cadence, activity preferences, attraction preferences and known disclosure refs. ConversationEncounter: participants, context, accepted intents, cooldown, task reservation, source events. RomanticAgreement: pair, status, consent receipts, boundaries, start/end times, date outcome IDs. SocialMemory: rootEventId, subject, category, source, valence, importance, intensity, timestamp, resolution. SocialPlan/Favor: IDs, participants, venue, schedule, accepted terms, cost, due/expiry, resources, cancellation and outcome. SocialCircle: members, shared activity refs, consent and last activity. Aspiration: resident, goal, target, desired tasks, fear weights, status, revision. RecreationSession: venue/station, activity/mode, rules version, participant IDs, fee/refund and prize reserve receipts, phase, turn/action IDs, score, timer, physical state, gear custody, NPC decisions, outcome and RNG/draw refs. WildlifeRecord: species, habitat, stable ID, state, population/replenishment event, catch/harvest provenance. RecreationClaim: session, subject ID, eligibility, reserve, settlement and dedup refs. See §4.22.13. PropertyBills: lotId, payer, period ID, due/grace, component amounts/payee IDs, total, state, settlement receipt. BankAccount: resident, kind, opened status, balance, opening receipt. Knowledge owns facts and rumor lineage; Relationships owns edges and agreements; Personality owns motivation/decision state; Tasks owns plans and reservations; Economy owns fees, Bills, ledger and settlements. Persist all by stable ID; each consequential outcome applies once. Keep sparse relationship graphs; at hourly evaluation only eligible known contacts, not all resident pairs. Reuse loaded/offscreen cadence and deterministic event ordering. No separate social currency or additional phone application.

<a id="sec-6-3-3"></a>
#### 6.3.3. Command and event contract

Every consequential command supplies a request ID and enough state/version context to detect stale access. Validation returns either a committed result or a structured rejection such as InsufficientFunds, CapacityBlocked, PermissionDenied, IncompatibleMembership, StaleQuote, InvalidState or TargetUnavailable. UI can translate the reason without guessing from missing items.

Execution sequence: read current state → validate → reserve as needed → prepare mutations → commit all affected authoritative records → publish committed events. On error release uncommitted reservations and leave prior state intact. If the engine lacks database transactions, implement an equivalent staged command/journal boundary in its save model. Do not claim atomicity by calling unrelated setters sequentially without recovery.

Event payloads include event ID, correlation/causation IDs, world time, affected stable IDs, reason and public/authorized visibility scope. Appearance, HUD, achievements, statistics and mission listeners consume committed events idempotently. A committed event can be redelivered after reload without paying again. Listener failure cannot roll back only one side of an already committed trade.

Fiscal and labor events include WageCalculated, PayrollSettled, WageClaimRecorded, TaxCollected, PublicFundingReceived, BudgetAllocated, DepartmentExpenseCommitted, UnionAgreementActivated, LaborDisputeOpened, CollectiveActionStarted and CollectiveActionResolved. Use the shared command/event boundary and stable source IDs. Tax, payroll and retail postings commit together with their associated item/lot movements; appropriation and expense commands validate purpose, authority, outstanding commitments and reserve. No receipt, mission listener, NPC simulation or reload may settle the same source twice. Visibility is scoped to participants, authorized records and known communicated consequences; fiscal and labor data are not global crime knowledge.

System-specific engineering integrations are specified in Section 4 under their respective systems.

<a id="sec-6-3-3-1"></a>
##### 6.3.3.1. Clock, weather, population and narrative integration

The overhaul uses the existing authoritative services. Add logical modules ClockPolicyResolver, WeatherController/RegionalClimate, PopulationAdmission, AdversaryCoordinator, NarrativeDirector, EncounterScheduler, CharacterHistoryIndex, SuccessionResolver and PersonalCrewCoordinator. Reuse audited event, task, navigation, perception, animation, rendering and save infrastructure; names are contracts, not claims about existing engine classes. Behavior-tree executors implement intents chosen by the existing utility/personality selector: sleep, work, idle, social, shelter, travel, encounter and recovery states share interruption/resume rules. Do not run a separate schedule AI alongside Personality.

| New record | Required fields and authoritative owner |
|---|---|
| ClockState / TimePolicyRequest | World ticks, conversion remainder, epoch, policy owner/priority/eligibility, prior eligibility context, last processed boundaries; shared Time service |
| County / City / District | Stable IDs, display names, commissioning revision, district type, facility and jurisdiction refs, climate tags; World catalog |
| WeatherState | Season index, current/target state, transition times, regional intensity, wetness aggregate, RNG/event refs; Weather service, with rendering caches derived |
| PopulationSlot / ArrivalPlan | Person ID, admitted/departed/dead status, reserved capacity, source, destination, travel, funding/item refs, post offer and acceptance; PopulationAdmission, referencing Resident/Identity |
| Agency / AgencyPost | County/city jurisdiction, city/sheriff type, roster, actual office, rank requirement, incumbent, account and qualification refs; Factions, with Dispatch owning incident allocation |
| AdvancedCharacterRecord | ResidentID, eligibility reason/root outcome, significance, index refs, scar refs, known-discovery refs, candidate/cooldown refs; Adversary owns narrative metadata only |
| NarrativeScenario / EncounterRequest | Versioned predicates, actor bindings, knowledge snapshot, score, draw, location/window, reservations, required items/costs, priority, expiry, cooldown, interruption/failure and presentation refs; Missions/Tasks execute, Director selects |
| RecoveryReturnRequest | Defeat/recovery IDs, survivor ID, healed prerequisites, custody restriction, earliest time, request/expiry and cancellation refs; Recovery authorizes, Director schedules |
| SuccessionOutcome | Position, former/new incumbent, qualifying achievements, appointing authority, support/election refs, protected-continuity plan and handoff receipts; Factions owns |
| CrewAgreement / CrewProgress | Consent, risk/payment/availability/access terms, assigned task refs, earned leadership receipts, roster/active caps and departure state; Crew owns agreements, existing owners commit wages/access/tasks |
| WeeklyCostSchedule | Lot/lease, payer/payees, period start/end, weekly amount/components, next due, transition stub, notice/grace and obligation refs; Economy/Property |

Domain events carry stable root outcome/event IDs, world timestamp, source/observer lineage, subjects, expected revisions, configuration version and transaction/resource references. Background workers may score immutable snapshots and prepare assets; one validated commit path per owner rechecks eligibility, source funding and reservations. Multi-owner outcomes use the existing atomic command/transaction orchestration, never sequential half-applied rank/property/cash changes. An actor cannot be in two places, occupy incompatible posts or execute visible and abstract copies of a task.

Save all added canonical fields plus RNG streams, processed boundaries, pending draws, cooldowns, arrival/capacity reservations, crew consent/wages, succession history, narrative expiry and known-discovery state. Do not serialize GPU maps, entity pointers, cached private read models or duplicate authority facts. Reconstruct IDs and owner references before resuming tasks; restore the actual persisted location/travel stage, not wherever a fresh schedule says the person ought to be. A missed schedule replans from current state. Loading does not teleport a detained resident to work, heal an injured rival, advance weather or fill a vacant office.

Index by resident, county, agency, membership, position, life state, availability, qualification, relationship target and scenario eligibility. All 500 people keep life/schedule state; detailed schedule caches and runtime presentation are bounded separately. Event-time offscreen updates replace unnecessary per-frame scans. Narrative evaluation uses a bounded affected-candidate set with at most 32 scored actor/scenario pairs per review batch; overflow resumes in stable order next batch. Critical law, medical, custody and task events are never starved by narrative processing. Queue capacity is 24 encounters and one active major scene; history compaction follows [§4.12.3](#sec-4-12-3). Do not implement the proposal's 20–35 significant-character suggestion as a limit on actual service rosters or identity persistence.

Integration order: shared clock and prospective financial timing; population/agency/region definitions and admission; weather state and schedule reactions; event/history and grounded adaptation; NPC advancement/succession; director and return scheduling; personal crews; presentation/intelligence; save migration and end-to-end validation. Each phase must preserve the existing money, law, task and personality contracts; no temporary parallel authoritative simulation is acceptable. Configuration validators reject undefined triggers, impossible trait combinations, missing dialogue/failure variants, inaccessible routes, unfunded outcomes and stale superseded values.

<a id="sec-6-3-4"></a>
#### 6.3.4. Authority resolution

Authority is computed from current membership/agreement, rank, qualification, duty/suspension, target scope, relationship, case/consent and available budget. Revalidate the Union/Mafia executive restriction at promotion and any grant of equivalent executive powers; recusal/delegation must prevent conflicting representation or self-approval. Government budget authorization and Military service authority are distinct from police membership; validate current office, delegated scope, service membership, post, rank and assignment. The President cannot grant themselves police powers or bypass an election; the General cannot change cases or budgets outside authorized scope. Military incident support additionally requires active six-star authorization and dispatch allocation; validate allocation purpose, reserve and commitment before expenditure. Union rank does not substitute for worker consent, employer agreement or legal authority. A mission can request authority through a defined temporary grant; it cannot bypass the resolver. Every grant has issuer, allowed actions, targets, start/end and revocation. A stolen badge/uniform or old UI panel cannot confer authority.

Commands and their completion stages revalidate revocable permissions. If a leader loses rank while an order is running, finish only safe already-committed physical stages; cancel unsupported future acts and return resources through valid tasks. Do not undo a completed delivery by teleporting goods back. A shared member's order retains its issuing faction so later selection changes cannot spend another treasury.

<a id="sec-6-3-5"></a>
#### 6.3.5. Knowledge resolution

Private simulation facts inform physical outcomes and debugging. NPC decision-making sees perception memories, trusted reports and authorized records only. Reports retain provenance; copied reports do not count as independent witnesses. Each reaction/reputation change identifies the information source that justifies it. Mission scripting must generate observation/report events where needed rather than directly informing every resident.

Visibility rules apply equally to HUD, minimap, dealer markers, police case panels and faction management. A supervisor can receive authorized reports without being omniscient. First/third-person camera changes cannot reveal hidden inventory, evidence or distant enemy coordinates.

<a id="sec-6-3-6"></a>
#### 6.3.6. Cross-system interruption and reservation cleanup

Death, arrest, disconnect from interaction range, mission failure, equipment loss and access revocation notify active tasks through shared events. Each interaction defines what was already committed and what remains reserved. Canceling a trade before commit returns reservations, not newly created refunds. Interrupting a reload preserves committed ammo movement. Losing a bag invalidates its hotbar references. Removing a superior suspends unauthorized future orders. Facility transfer interrupts active work, preserves committed facility resource outcomes and active time, and grants no bonus for unfinished sessions; previously settled credit remains unchanged.

Reservations require an owner, expiry/recovery rule and cleanup path. Persist them alongside the owning task/session. On load, validate owner existence and phase; repair only through documented cancellation/reconciliation, never by deleting arbitrary item records. Detect cycles in containment, task dependencies and actor reservations.

<a id="sec-6-3-7"></a>
#### 6.3.7. Versioning and legacy migration

**Recreation v0.2.6:** Preserve existing pool, darts and golf historical results and paid fees. Resume compatible active sessions under their saved rules or cancel safely with original reservation/fee policy; never reinterpret committed scores under new rules. Initialize new stations and wildlife from authored scenario records once, without new human residents or free equipment/money.

**Gambling v0.2.5:** Preserve historical outcomes, balances and existing casino ownership. Resolve legacy committed even/odd and Blackjack rounds under their saved rules before activating new game definitions. Initialize missing venue/station records without granting equipment, capital or customers; allocate only existing authored assets or explicitly funded scenario acquisitions. Migration retries must not duplicate any claim, wager or draw.

Legacy saves, if present, must be converted to the current configuration in one atomic upgrade transaction before simulation resumes. Legacy values do not define current gameplay rules.

Version saves and static content separately. If older saves exist, migrate applicable records explicitly; their existence is not assumed. Map Civilian to no membership, service/medical work to employment plus applicable qualification, Merchant to valid management agreements, Independent Criminal to contracts, Mafia to Italian Mafia membership and Law Enforcement to its membership/qualification. Retire legacy Street Gang/Criminals and Yakuza memberships through an explicit migration to inactive historical affiliations, not automatic Mafia or Union membership. Preserve identities, valid employment, personal assets, known relationships, historical reputation, legal obligations and committed transaction history. Retired organization-owned assets and obligations remain in a named legacy estate/settlement record with no joinable membership or command access; use an explicit authorized resolution rather than gifting them to the Mafia. Cancel obsolete uncommitted orders/offers and release reservations without duplicating rewards; archive obsolete promotion content. Map retained ranks through equivalent permissions. Union starts with no automatic player membership. Initialize new treasury/budget accounts only through documented scenario/external funding or authorized transfers. Apply taxes and Union benefits prospectively; do not reassess historical settled transactions. Preserve unpaid legacy obligations at their original earned terms and reconcile new funding once.

Convert old bounded item lists into deterministic grid placement and preserve IDs/quantities. Overflow enters a named reclaim container with a player notice. Convert existing jail obligations into the new sentence record without erasing remaining time. If an old case lacks response history, derive a migration tier from recorded offense data and mark its provenance; never invent a player's lifetime high-star history. Log every fallback.

If legacy fractional currency exists, migrate once at a versioned boundary: round each canonical balance/lot and each outstanding obligation with R, preserve settlement relationships, and record the signed difference in an explicit migration reconciliation ledger (not a gameplay source). Do not independently round derived totals, bank reserve backing and its mirrored liability, or replay historical receipts. Validate each mirrored posting and reject an unreconcilable save without altering it. Migrate legacy scalar cash into canonical currency lots exactly once per source balance, including resident, shop and faction cash. Use deterministic IDs and a migration receipt; if physical cash already exists reconcile rather than mint again. Preserve excess in a named reclaim container, preserve bank balances, and validate pre/post totals and lineage before committing. Migration must preserve finances, items, identity and valid obligations. If a record cannot be migrated safely, stop with a clear diagnostic and preserve the old save. No silent scenario reset. An engine/source audit can confirm no legacy compatibility is needed, in which case establish the current schema as the first game schema and retain the mapping for compatibility reference.

**Banking and financial compatibility.** Preserve all funded bank balances, currency lots, committed receipts, property titles and existing obligations. Remove obsolete Checking capacity-tier and eligibility fields from active rules, retaining historical earned-income statistics. If Savings was already unlocked in a valid prior save, mark it opened with a migration receipt; do not charge or move another $500. If locked, retain unopened state and require the new teller opening transaction; any nonzero locked balance is an integrity error to reconcile, never delete. Cancel uncommitted purchase/trade/bank sessions that used obsolete tender or withdrawal rules and release reservations. Do not retroactively reassess already settled or waived recovery fees. Initialize Bills schedules for existing owners at migration time plus three world days; preserve existing lease due times. Initialize missing business commitments from actual agreements and outstanding claims, never invent capital. Rebuild statistics from available committed history, label incomplete historical totals if source events are unavailable, and initialize empty goal metadata. Record migration version/ID and pre/post financial reconciliation. Repeat migration must be a no-op.


Personality migration: for an existing 19-profile catalog, preserve T01–T19 IDs and flee/fight values, replace opaque legacy data with the new local name/objective/bias tuple, initialize previously unused slots 5–7 to zero and apply their new definitions prospectively. Preserve active channel values and timers when compatible. For a save without a Personality System record, resolve authored assignments from the scenario's stable resident IDs and generate ordinary assignments once from resident ID, saved world seed and pinned generator version. Preserve existing needs, relationships, awareness/knowledge, task progress and all committed outcomes. Initialize newly introduced transient channels to configured baselines unless a supported legacy state has explicit semantic mapping; do not infer fear/anger from criminal record or faction. Preserve legacy observations as references, never fabricate memories or replay historical stimuli. Record catalog version, migration receipt, old/new reference mapping and fallbacks. Reconcile existing active task/encounter ownership before enabling the new selector. Invalid references stop migration with a diagnostic and preserve the prior save. No reroll or reset of existing authored personality if already valid.

**Government and Military compatibility.** Preserve all existing resident IDs, factions, memberships, employment, ranks, bank balances, Savings status, currency lots, taxes, receipts, obligations, ownership, missions, cases, custody and recovery history. Add four-faction catalog (retain original three IDs) and separately typed Military service catalog with five tiers each. Add seven Government officials and 50 Military residents using unique deterministic migration IDs, declared scenario arrival/grant sources and funded public employment; do not convert or duplicate existing residents. Create public facilities, position records, service accounts, starter equipment and prospective appropriation/three-day reserve increment with explicit migration funding receipts; do not debit private accounts or alter old tax allocations. Anchor existing world clock to the versioned Monday 00:00 epoch without moving current elapsed time; initialize last processed Sunday to the latest boundary at or before migration, so no historical replacements are replayed. Initialize full new Military roster, empty election history and current executive incumbent, no automatic player rank. If an existing valid case is at six stars, issue the new emergency authorization once on migration after revalidating the existing case/phase and roster; do not alter historic peak, custody sentence or fees. Release stale uncommitted police-only allocation requests and rebuild through Dispatch. Validate all compatibility and position invariants, reconcile pre/post money with only declared new funding, record migration ID, and make retry a no-op. Apply banking and financial compatibility first.

**Melee combat compatibility.** Preserve existing resident identity, injuries, combat resources, equipment, personality and committed outcomes. Generate missing combat profiles once from stable resident IDs, saved world seed and pinned generator version; retain authored or compatible existing skill data without granting expertise from faction rank. Reconcile active actions at a stable boundary, release invalid uncommitted reservations and retain committed contact receipts. Record migration receipt; retry is a no-op.

**Commodity migration.** Convert legacy commodity quantities using one Tier I capacity per old unit, retaining original acquisition cost, provenance and confirmed legal obligations. Derive package tiers and allocate valid footprints atomically; preserve overflow in explicitly identified owner reclaim storage with a notice if the original container cannot accommodate it. Do not convert existing evidence into freely transferable stock or reassess prior fines. Record migration version and quantity conversion once.

**Population, equipment and legal compatibility.** Retain every valid resident, bank balance, Savings status, currency lot, tax/fee, title, possession, public-service roster, election, Military calendar and authorization, mission and confirmed legal obligation. Seed new ambient records empty and start normal population evaluations; assign Mafia membership to ten eligible existing civilian resident IDs only for new games or explicit validated missing-scenario migration; never overwrite player progress or create extra residents to force the initial roster on a progressed save. Map missing mask slot to empty and missing facial hair to Clean Shaven; preserve existing compatible hair IDs with explicit catalog mapping. For legacy unidentified dormant cases whose active response ended, commit terminal closure and purge operational references before restoring AI. Preserve active cases and confirmed warrants; no retroactive debt or identity changes. Derive custody presence from committed booking/escape/discharge history, not sentence balance; escaped residents remain fugitive outside facility. Rebuild dropped-weapon markers from eligible canonical world instances; never create missing guns. Reconstruct object collision from saved destruction state. Initialize new patrol/task assignments without duplicating existing dispatch. Migrate atomically with a recoverable backup and schema marker; rerun migration idempotently. Reject ambiguous corrupted records for explicit repair rather than guessing. No new money or property is introduced by migration.


**Social and property continuity.** Preserve all valid existing Checking accounts as open with legacy opening receipt, never assess $50 retroactively. New residents start unopened. Existing Savings and balances remain unchanged. Preserve old maintenance liabilities as historical standalone claims; cancel future maintenance-only schedule and create first Bills period at the next existing due time with no overlapping assessment. Preserve existing affinity, commitments, known identity and pet state. Initialize familiarity to 10 for known introductions, otherwise 0; generate preferences once by saved seed, four new motivations to baselines, and empty future plan/circle records. Do not fabricate dates or invalidate an existing mutually accepted romance; existing partner status is retained, new advancement follows new conditions. Preserve all authoritative facts and event lineage. Migration is atomic and idempotent.
**Island simulation compatibility.** Resolve the actual saved schema marker through an explicit compatibility map. Back up and migrate atomically after applying any required earlier compatibility steps; failed validation preserves the original. Record migration ID and exact funding, and make replay a no-op. Reconcile agency rosters in the same transaction.

1. Preserve all resident/item/account IDs, balances, ledgers, memories, personality references, relationships, memberships, qualifications, titles, leases, actual locations, tasks, legal cases/terminal closures, sentences and prior outcomes. Do not infer rival history or criminal knowledge from private facts. Retain historical deaths as final. Rebind valid existing people into the shared population registry without granting assets again.
2. Preserve the current absolute world timestamp, weekday, elapsed calendar and already processed boundary IDs. Switch subsequent normal advancement to 96 minutes per day. Do not stretch world dates, repay historical wages or replay Sundays. Preserve partial shift earned fraction and frozen pay/eligibility; use 25.6-minute duration for newly accepted standard shifts. Finish an in-progress old-duration work segment at its accepted terms; do not retroactively reduce wages or multiply progress. Preserve current need values and apply new accrual rates prospectively. Existing action timers, custody seconds and Focus meter remain unchanged.
3. Keep assessed rent/Bills and paid historical periods at their original amounts and debtors. For an existing rental, honor the prepaid/accepted current period and its next boundary; begin the next seven-day prepaid rental at that boundary for $420/$1,400. For owned-lot Bills, preserve the scheduled old-period invoice amount at its existing next due boundary, representing its already-running service period; then start the first seven-day service period, invoiced seven days later at the new rate. Thus no overlap, skipped earned period or retroactive weekly charge. Store the old-period transition stub explicitly and do not reset the due date through sale, reload or migration. Rebuild weekly sinking reserves prospectively from the correct next-period start without debiting money.
4. Map the original county to Tropica and its city to Paradise City. Map the original two districts to Coral Mile and Palmhaven through a versioned zone-ID table; attach existing civic/industrial facility zones to Civic Key/Tideworks only when their authored zone map is supplied. Preserve old IDs as aliases, source-case jurisdiction and historical location references. Missing map evidence blocks only unsupported reassignment/commissioning and produces a repair diagnostic, never guessing an actor's position. Existing police become the city department, not duplicate county officers. Commission a funded seven-post Sheriff office using eligible willing existing residents first and bounded declared arrivals where needed. Do not change historic response peak, guilt, custody sentence or fees. Active lawful five/six-star cases create one prospective Sheriff authorization after revalidation; no retroactive pursuit costs.
5. Set island capacity to 500 including the player. Do not immediately seed a progressed save to 500 or delete residents above it. Existing living residents occupy slots, departed/dead people retain archive references. New civilian arrivals use the normal four-per-day admission ceiling, supplied accommodation and explicit external funding; full saves defer arrivals. New games alone seed 499 NPCs. Existing ambient people join the same pool; their previous funded assets and case continuity remain intact. Military vacancies use valid local recruitment or capacity-checked Sunday arrivals, with no extra 501st person. Legacy over-cap saves block admissions until legitimate departures reduce the count; no forced eviction or record loss.
6. Initialize weather to Clear with the existing world's season index and a new saved transition seed; begin ordinary progression from migration time without historical storm replay. Add empty narrative queues/crew agreements, zero significance unless a mapped retained qualifying outcome explicitly supports an initial value, and existing authored protection/mission reservations. No manufactured scars, transformations, returns, rewards, election ballots or NPC promotions. New systemic eligibility applies prospectively. Existing generic follow orders remain their original faction tasks, not free personal crew slots.
7. Recalculate future agency payroll/appropriations and protected reserves from actual commissioned posts and explicit funded commitments. Preserve existing public and private balances; any one-time Sheriff commissioning funding is a declared migration appropriation with stable receipt, never a hidden rebalance or private-account debit. Increased civilian supply capacity is separately funded through actual imports and supplier contracts. For this historical migration, any subsequent county activation requires a versioned relocation, staffing, map, budget and capacity plan; migration does not create officers offscreen.
8. Validate population accounting, post occupancy, single task ownership, legal lineage, outstanding financial totals, item provenance, weekly transition boundaries, time policy ownership, source knowledge and protected progression reachability. Log preserved legacy exceptions and all old/new IDs. Commit the current save schema only after successful reconciliation; repeat migration leaves every balance, population slot, timestamp and event count unchanged.

**Agency roster compatibility.** Reconcile existing rosters against the current authorized posts without deleting residents or exceeding the 500-person cap. Transfer excess police and sheriff personnel to civilian/independent status, preserving IDs, memories, relationships, employment history and legal records; mark former qualifications historical. Reconcile specialist qualifications under the eight-person dual-role Regional Tactical Team cap; personnel not selected remain in their home departments. Assign district home populations using [§3.1.1](#sec-3-1-1) for commissioned counties. Recalculate agency payroll, appropriations and the protected three-day reserve from authorized posts (sheriff payroll per [§4.19.8.1.1](#sec-4-19-8-1-1)); record declared migration appropriations. Validate population accounting, post occupancy and pursuit caps before committing the current save schema. Repeat migration is a no-op.

<a id="sec-6-4"></a>
### 6.4. Configuration

<a id="sec-6-4-1"></a>
#### 6.4.1. Canonical design decisions

| Area | Binding requirement |
|---|---|
| Version and scope | DarkProject v0.2.3; development and release scope in [§3.1.1](#sec-3-1-1); current systems described in this document define the playable game. Player choices remain voluntary. |
| Identity and progression | Independent employment, compatible memberships, four formal factions and Military with five tiers each; authored player milestones, equivalent NPC achievements, systemic eligible leadership turnover and protected player/story continuity. |
| Currency | Whole dollars; half-up rounding; 6% income tax, 3% sales tax, 5% eligible Union wage bonus. Checking opens for $50 Pocket Cash at staffed teller; unrestricted once opened; Savings opened with $500 at a teller, deposits via ATM/teller, withdrawals at teller only. Lawful retail chooses cash or Checking; illicit/informal trades cash only; title purchases Checking only. |
| Public finance | Scheduled off-island appropriations, protected essential reserve and locally funded tax contributions; no emergency cash creation. |
| Government/Military | Four formal factions, five careers; elected President after Vice President, no recurring term; mutually exclusive public careers and no Union/Mafia membership; 50 Military posts including player, Sunday 06:00 vacancy intake and up to 35 deployed with 15 retained at full strength. |
| Personality | 19 distinct operative temperaments and 18 active motivation channels, authored important characters and stable seeded ordinary residents, scoped knowledge, bounded learning and equivalent offscreen decisions. |
| Property and life | Residential/commercial titles, leases, lot-specific Bills, safehouse, customization, directional relationships, romance, social activities, autonomous social life, simple roommate access and pet care. |
| World | Geography and development/release scope: [§3.1.1](#sec-3-1-1); resident allocation: [§4.11](#sec-4-11). |
| Interaction | KLASP is the single contextual entry point; physical items, funded transactions, shared inventory/appearance; two sidearms and two longarms; original phone shells and exactly six applications. |
| Combat and justice | Grounded combat, unlockable player-elective Focus, independent legal evidence, highest qualifying peak tier for custody, jail sleep and optional work in both facilities, separate death/arrest fees without duplicate losses. |
| Balancing | Numeric defaults are initial configuration, changed only by versioned tuning with regression tests; canonical rates, caps and behavioral contracts are binding. |

<a id="sec-6-4-2"></a>
#### 6.4.2. Initial configuration and deterministic content selection

The following are binding initial configuration values. Explicit per-item, offense, mission or service values take precedence. For unspecified selection within a numeric range, use the lower-middle integer for nonfinancial counts, half-up midpoint for monetary values, or arithmetic midpoint for continuous parameters. Eligibility ranges remain bounds. Deliberate variation uses saved seeded draws at the defined event boundary; never reroll on UI reopen or load.

| Configuration | Initial value or selection rule |
|---|---|
| Resident scenario | [§4.11](#sec-4-11); all 19 temperaments represented. |
| Shared clock | 96 normal active minutes/day, Monday 00:00 epoch; modal 0, cinematic explicit, selector .20, Focus .35, social .75, normal 1; no scale multiplication or offline progress. |
| Weather | Hourly review; two-hour minimum state; ten-world-minute blend; Dry/Wet alternate every 28 world days; region definitions and gameplay limits in [§3.1.2](#sec-3-1-2). |
| Sheriff / city agencies | Varied city departments (Paradise City 16, Scab City 12, Rockmore 9, Suerte 7) and sheriff offices (Tropica five, Chabola four, Rocosa three, Paramo three); Sheriff pursuit at 5+ stars; county caps Tropica 3, Chabola 3, Rocosa 2, Paramo 2; island Law Enforcement pursuit cap 28, separate Military cap 35. |
| Narrative and crews | Advanced faction/conflict participants; 24 queued, one major active, four major activations/day, three active-minute global cooldown; personal crew 3/5/8 roster and 1/2/3 active with overall six-order ceiling. |
| Ordinary opening hours | Retail 08:00–20:00; restaurant 07:00–22:00; casino 12:00–02:00; bank 09:00–17:00; public emergency response, custody intake and accessible ATM 24 hours. Other administrative counters 09:00–17:00. Explicit shifts must cover required services. |
| Shifts | 25.6 normal active minutes; stagger start times within operating hours and provide actual staff coverage. Paid rate by agreement; use range rule above for baseline gross pay. |
| Rent | $420 residential and $1,400 shop lease per seven world days, one world day grace; residential title $2,500, commercial title $5,000. |
| Banking and finance | Teller 09:00–17:00; ATM 24 hours; Checking opens for $50 Pocket Cash, initial balance $0; Savings opens with $500 Checking transfer; no other bank fees or interest; ten named savings goals; three-day payroll/supplier reserve plus weekly rent/Bills sinking reserve. |
| Bills and appraisal | Lot-specific Bills every seven world days, one day grace, amounts and payees in [§4.6.6](#sec-4-6-6); pawn offer 60%, resale 85% of condition-adjusted reference price; one world-hour quote validity. |
| Basic stock | Ten units per ordinary retail SKU, three per firearm/phone SKU, five per clothing SKU/variant; supplier order up to ten units except funded staple-food wholesale batches up to 500 under [§4.6.4.2](#sec-4-6-4-2); one world day delivery, funded by actual buyer. No automatic stock creation. |
| Service defaults | Staff service consumes one supply unit, 10 action seconds; greeting is immediate; a physical handover has a 1-second action reservation. Existing explicit interaction rules override these values. |
| Gambling | All game rules, stakes, payouts, casino/street GUI variants, staffing, funding and lottery configuration in [§4.21](#sec-4-21); retained even/odd $10 stake, $20 total win. |
| Dealer quote and negotiation | Daily quote refresh at 00:00; saved seeded variation in integer basis points −500 to +500; dealer buys at 80% and sells at 120% of reference × modifier, rounded once to whole dollars, minimum $1. Three package quantities 1, 3, 5 capped by available stock; deduplicate capped quantities; counterproposal discount 0%, 5% or 10% from standard package price. An ordinary standard package is available whenever contact access is valid; counterproposal discounts of 0%, 5% and 10% are eligible when dealer relationship is ≥0, ≥25 and ≥60 respectively; new session cooldown one world hour; quote expiry next refresh. Demand event +10% for one day; delivery event supplies ten units from the funded import. Apply bounded price modifiers in event-ID order, clamp aggregate modifier to 75–125%, never change a committed quote. |
| Relationship and pet | Affinity and care rules in [§4.5](#sec-4-5); one resident-owned pet scenario and one pet feeding anchor. |
| Basic UI/context | If no more specific value is defined, direct interaction range 2 meters, contextual focus range 5 meters, hold threshold 0.5 action seconds, cancellation on loss of range/access or invalidation. Stable tie-break by definition ID after explicit priority and distance. |
| Public finance | Daily scheduled appropriation and tax allocation at 00:00; protected reserve and weekly schedule review in [§4.6.5](#sec-4-6-5); retain 70% local tax police / remainder civic, with separate scheduled Military funding. |
| Government and Military | Government seven positions (3/1/1/1/1); Military 50 posts (32/10/5/2/1), including player when enlisted; Sunday 06:00 intake; up to 35 emergency assignments with 15 retained at full strength; salaries and election in [§4.7.9](#sec-4-7-9)–[§4.7.10](#sec-4-7-10). |
| Autonomous operations | One world-hour evaluation; no more than one consequential operation per formal faction or Military service per hour, with the floors in [§4.9.2](#sec-4-9-2). |
| Locomotion and animation | Baseline walk 1.5 m/s, run 3.0 m/s, sprint 5.0 m/s, crouch 1.0 m/s; acceleration 6 m/s², deceleration 8 m/s². Use finished compatible animations . These values apply only where an existing audited action definition does not specify a value. |
| Combat action defaults | Unarmed light: 0.15 s windup/0.10 s active/0.30 s recovery, 1.2 m reach, 10 health damage, 8 stamina cost. Heavy: 0.30/0.15/0.50 s, 1.2 m, 20 damage, 18 stamina. Block frontal cone 120°, reduce qualifying damage by 70%, costs 5 stamina per hit; dodge 0.35 s, 15 stamina, no invulnerability; counter window 0.35 s; grapple reserve at ≤1.0 m, alignment ≤0.5 m, duration ≤2 s, 20 stamina, escape after 1 s of held input. These are provisional prototype baselines for compatible individual actions, not universal limits on contextual reach, damage or persistent grapples. The two-second grapple duration and one-second escape apply only to a configured basic hold variant; persistent grapple states use their own transition and resistance definitions. Existing weapon, action and competition definitions override these baselines. Final values require versioned testing under [§4.18.3](#sec-4-18-3). |
| Health and recovery defaults | Health, armor, stamina and balance 0–100; initial health/stamina/balance 100, armor from equipped item. Uninjured stamina recovers 10/s after 1 s without exertion, balance 15/s after 1 s without a hit. Injury levels mild/moderate/severe apply 10%/20%/35% reductions to the relevant capability; cap combined reduction at 60%. Downed recovery window 30 action seconds; stabilize within the window via authorized aid; no passive health regeneration. |
| Evidence and search defaults | Identity thresholds in [§4.19.1](#sec-4-19-1) and arrest gate [§4.19.2](#sec-4-19-2). For a newly acquired qualifying observation, deduplicate by lineage and use the highest confidence per attribute; matching independent evidence raises combined confidence by `1 − product(1 − confidence_i)`, and credible contradictory evidence multiplies the result by `1 − contradictionConfidence`. Use a 0.10 hysteresis for officer awareness; do not apply confidence aggregation as proof of guilt. If no specific search budget is authored, use 30 action seconds per peak tier with no new credible observation, then finish the active response using the terminal unidentified closure or confirmed-identity dormant rule; only eligible live or confirmed-identity cases may reactivate. |
| Regional Heat | Start at 0, clamp 0–100. On first credible reported incident add 5 × incident response floor to its district; deduplicate by incident ID. Decay by 5 per world hour without a new report. At Heat ≥50 prefer existing discretionary patrol assignments to that district; no new officers or independent legal grounds. |
| Personality selection | For ordinary NPCs with no authored weighting use equal weights among eligible definitions, saved seeded selection; quantize seeded offsets to .01. Resolve tied utility using the objective order in [§4.10.8](#sec-4-10-8), then stable ID. Use the listed eight combat policy names with required task and eligibility fields; initial bravery factors remain [§4.10.3](#sec-4-10-3). |
| Missing content configuration | Author one concrete eligible variant for each required action and outcome, including cancel/failure; validate all assets, numeric fields, access, timing, resource costs, ownership, effect and fallback before loading. No null, zero or placeholder default may bypass an explicit requirement. |

<a id="sec-6-4-3"></a>
#### 6.4.3. Game Tuning and Behavior Standard

These defaults make implementation concrete. They are configurable and subject to measured playtests; they do not authorize changing approved behaviors such as four-firearm capacity, payment routing or prison sleep policy.

| Topic | Initial default / boundary |
|---|---|
| Player start | $100 Pocket Cash, unopened Checking and Savings; no job/faction/real estate/firearm; base underwear only; one Pane Phone. |
| Accounts | $10,000 Pocket Cash maximum; Checking initially unopened, $50 cash opening fee at staffed teller, no cap thereafter; $500 transfer opens Savings; ATM deposits, teller-only Savings withdrawals; no interest or other bank fees. |
| Payment routing | Lawful retail: Pocket Cash or Checking; illicit/informal: Pocket Cash only; title: Checking; other obligations follow [§4.6.2](#sec-4-6-2). |
| Recovery fees | $100 death; $150 formal arrest; both for pursuit-death booking, each once; unpaid balance remains a separate obligation. |
| Clock | One world day = 96 normal active minutes; one world hour = four real minutes at scale 1; shared social dilation .75; pause/offline frozen; event-aware sleep and narrative batches. |
| Jail/prison | Initial 3–10 jail / 10–20 prison active minutes; jail sleep permitted; both facilities offer three activities; kitchen/laundry 45s Jail / 60s Prison, 80% minimum accuracy; cleaning 5/10 objects, no hard deadline; fixed passing credit 60s Jail / 120s Prison ([§4.19.4.2](#sec-4-19-4-2)–[§4.19.4.7](#sec-4-19-4-7)). |
| Grid | Base 8×5 cells; backpack 5×4; duffel 6×5; ordinary storage locker 10×8. Rotation permitted; no bag nesting. |
| Bag equipment | One backpack slot and one duffel slot; body-capacity and two bag grids remain separate. |
| Hotbar | Five carried usable references; no direct firearms in general item hotbar. |
| Gun capacity | Two sidearms and two longarms; bags cannot increase it. |
| Factions and Military | Four formal factions plus Military service, five reachable tiers each; compatibility, executive conflicts and position restrictions under [§4.7](#sec-4-7). |
| Taxation and Union wages | Canonical 6% income tax, 3% sales tax and 5% employer-funded eligible Union wage adjustment; protected essential-service funding with explicit external appropriations ([§4.6.5](#sec-4-6-5)). |
| Direct orders | Faction tier caps 0/0/2/4/6; personal crew stages 1/2/3 active with roster caps 3/5/8; maximum six total player-issued orders; actual availability/resources required. |
| Reputation | One −100 to +100 approval value per resident–faction or resident–service pair; knowledge-grounded changes. |
| Population | [§4.11](#sec-4-11). |
| Market | Six commodities, three dealers, daily quote refresh; four automatic packaging tiers per commodity, 1×1/1×1/2×1/2×2 footprints, commodity-specific capacities, value anchors and independent quantity-risk multipliers in [§4.8.2](#sec-4-8-2). |
| Negotiation | Buying budget 3 proposals; selling challenge 30 active seconds; accessibility extends/removes deadline without increasing profit. |
| Health/resources | Health/armor/stamina/balance normalized to 0–100; per-weapon/attack data define final damage/costs. |
| Focus | Progression unlock; 100 maximum, 20 units consumed per active real second; 0.35 world time scale; regeneration under [§4.18.10](#sec-4-18-10). |
| HUD fade | Contextual status stack fades after 5 seconds without relevant events; minimap and time/day remain; reveal input holds full status. |
| Local simulation | Initial operation interval 1 in-game hour; at most one consequential operation per formal faction or Military service per interval; no cascading war. |
| Property | One-day rent grace; one active safehouse; one mandatory residential ($2,500) and one commercial ($5,000) title-transfer scenario. |
| Scope | See [§3.1.1](#sec-3-1-1); final vehicles, mass content production and complex courts remain later. |

<a id="sec-6-4-3-1"></a>
##### 6.4.3.1. World balance and simulation limits

Ordinary funded wages support rent, food and discretionary customization according to the price and tax schedules. Essential operations use the protected three-day reserve and declared appropriation schedule ([§4.6.5](#sec-4-6-5)); local tax receipts contribute to operations rather than guaranteeing self-sufficiency. Preserve the 70/30 allocation of local tax receipts, 6% income tax, 3% sales tax and 5% Union wage adjustment. Full authorized service rosters, medical/custody demand, concurrent incidents, Sunday intake and business obligations use their existing funding and scheduling rules; shortages preserve outstanding claims and defer discretionary spending. Simulation cadence and spatial filtering follow [§4.10.13](#sec-4-10-13). Never alter authority, economic conservation, consent or operational response floors to reduce workload.

<a id="sec-6-5"></a>
### 6.5. Social and Financial Continuity

The same resident can be a friend, coworker, rival in one direction and business contact without a duplicate identity. A rejected conversation leaves all agreements unchanged. A material favor, completed game, date, apology or rumor uses its own root outcome and cannot be duplicated by repeated input, interrupted handover, streaming or loading. A closed venue, unpaid fee, unavailable partner, danger or due duty cancels or reschedules an uncommitted social plan without inventing attendance. An offscreen relationship transition obeys the same knowledge, consent, costs and protected continuity as a loaded encounter. A resident can pursue an ordinary career without romance, hobbies or social ambitions; autonomous residents continue living their own lives.

Checking opening and lot Bills are funded transactions. With $49 cash a new resident cannot open Checking; with $50 the bank receives exactly $50 and the new account holds $0. An initial standard residential lot incurs $140 per seven days, a standard commercial lot $420; their combined outstanding amount is $560, without counting individual invoice lines as additional debts. A safehouse change does not alter either invoice. Existing bank balances and prior assessed obligations survive save continuity.

<a id="sec-7"></a>
## 7. Development

<a id="sec-7-1"></a>
### 7.1. Current Requirements and Future Expansion

| System | Complete Paradiso requirement | Later expansion |
|---|---|---|
| Identity and appearance | Identity-only creator; equipment-driven player/NPC bodies; paid customization; saved outfits. | Large final-art catalog. |
| Factions and Military | Four formal factions plus separately joinable Military service, five five-tier ladders, compatibility and executive conflicts, authored player promotions, equivalent systemic NPC advancement, presidential election, eligible NPC succession/takeover, real command, distinct headquarters and weekly replacement intake. | Multiple families/gangs/agencies and player founding. |
| Work and business | Independent jobs, qualification, management, restrictions, real wages, 5% Union benefit, representation, labor disputes, voluntary collective action and employee automation. | Complex manufacturing and franchising. |
| Economy | Real stock, imports, ledgers, two bank accounts and derived Pocket Cash, purpose-based payment routes, unrestricted Checking, teller-opened Savings, cash cap, persistent fees, business reserves, appraisal and finance reporting, 6% income tax, 3% sales tax, public treasury, appropriations and funded department budgets. | Broad regional supply chains and additional tax types. |
| Life | Needs, routines, relationships, basic mutual romance, roommates and pet adoption/feeding/bond; complete Personality System ([§4.10](#sec-4-10)): authored/seeded profiles, motivations, fear, social escalation, descriptors, memory, weighted responses, learning and offscreen equivalence. | Rich families, extensive pets, social campaigns and expanded profile/content libraries. |
| Property | Rent, purchase one residential and one commercial unit, furnish, recurring Bills, safehouse, access, wardrobes and local storage. | Broad purchase market, mortgages and structural building. |
| Law | Distinct city police and county Sheriff agencies, 5+ star Sheriff response, shared jurisdiction handoffs, cases, witness reporting, evidence gathering, scene investigation, five identification Heat channels, friendly NPC associations, officer recognition, phase-aware 0–6 stars, dynamic perimeters, regional Heat, warrants, Bounty, notoriety, bounded tactical response. | driving pursuits, courts and capture-reward gameplay. |
| Custody | County Jail and State Prison, sleep policy, active/labor sentences, pursuit-death routing, escape, recapture and discharge. | Larger facility content and extended prison storylines. |
| Inventory | Rectangular footprints, rotation, stack split, five-slot hotbar, bags, equipment, storage and automation. | More container/processing varieties. |
| Weapons | All 27 canonical firearm models across nine classes, complete melee/explosives, four-firearm limit, attachments, upgrades, finishes and individual animation/audio assets. | Additional noncanonical weapons. |
| Combat | Responsive gunplay, exclusively third-person unarmed and melee-weapon combat, all listed disciplines and proficiency levels, contextual attacks, grappling/ground combat, physique adaptation, individual training and NPC tactics, cover, injuries, physical reactions and unlockable Combat Focus. | Additional disciplines, attacks, enemy types and post-release tuning. |
| Trading | Six drugs, three dealers, buying/selling minigames, demand/supply events, persistent stock/funds and statistics. | Larger markets, production and extensive campaigns. |
| Sports and recreation | All eleven fully playable activities, venues, equipment, AI, physics, rules, records, wildlife and funded settlement under [§4.22](#sec-4-22). | Additional courses, team sports and tournaments. |
| Gambling and casinos | All ten casino configurations, Italian Lottery, retained even/odd, authentic Casino and Street GUIs, actual NPC opponents and player ownership; [§4.21](#sec-4-21). | Real-money gambling is excluded permanently; structural construction remains deferred. |
| World and missions | Regional weather, 500-person persistence, offscreen routines, bounded faction trade/recruitment/skirmishes/local control changes, labor disputes, collective action and fiscal operations, story-protected characters, systemic eligible NPC succession/control changes, Adversary Director, personal crews and reserved authored missions. | large wars and broader political simulation. |
| Phone System | Three distinct physical phones, six apps each, purchase/switch, calls/messages, live camera, ten save-contained photos per device. | Additional models, apps, sharing and expanded communications. |
| Presentation | Specified dynamic HUD, attaché inventory, weapon customization and two trading interfaces; accessible input. | Additional visual content. |
| Buildings/security | Functional catalog, county services, one prison, residential and commercial title transfer, schedules, alarm/CCTV profiles, local recording lifecycle and five shared objects ([§4.20](#sec-4-20)). | richer facility content and property market. |
| Transport | Walking and camera controls; compatible future vehicle references. | Cars, motorcycles, bicycles, traffic and vehicle storage. |

Weather, the 96-minute clock, weekly housing costs, 500-person population, advanced faction/conflict narratives, personal crews and Sheriff response are current implementation requirements. Development and release scope is specified in [§3.1.1](#sec-3-1-1). Single-player remains the target. No multiplayer, server-authoritative networking or mod framework is required. Animation and physics use shared engine facilities.

<a id="sec-7-2"></a>
### 7.2. Gameplay Validation

The following scenarios define observable system behavior and valid state transitions. Preconditions refer to the relevant persistent world state; player participation remains elective.

<a id="sec-7-2-1"></a>
#### 7.2.1. Observable gameplay outcomes

The following scenarios describe observable game outcomes.

| ID | Test | Resulting behavior |
|---|---|---|
| A01 | Creation and continuity | Three name fields only; cancel creates nothing; confirm creates one underwear-only resident with correct funds and one active Pane Phone. Both cameras and interiors preserve identity. |
| A02 | Equipment rendering | Equip/remove each garment and gear slot; player, NPC and previews show committed items with no stale meshes; empty slots expose base body fallback. |
| A03 | Real commerce | Buy actual stock and complete a funded shift; both accounts and stock reconcile; insufficient funds/stock rejects without partial change. |
| A04 | Import and theft | Theft moves actual property; declared imports restore goods through a source/cost/delivery ledger. |
| A05 | Payment purpose | Lawful retail totals $999 and $1,000 accept either Pocket Cash or Checking; informal and illicit trade rejects bank tender; title purchase rejects cash; no split tender, fallback or direct Savings spend. |
| A06 | Capacity and overflow | $500 nontaxable payout into $9,900 Pocket Cash credits $100 and preserves the $400 claim/source; taxable wages use [§4.6.5](#sec-4-6-5). Over-cap ATM transfer rejects. Trade quantity over-cap rejects. |
| A07 | Banking | Checking opens at staffed teller for $50 cash, starts at $0, and accepts funded credits above all former gameplay limits; $499 cannot open Savings, $500 can at a staffed teller; account remains open at $0; ATM permits deposits but rejects opening/withdrawal; teller withdrawals require opening hours and settle once. |
| A08 | Property | Rent, furnish, grant/revoke access, show due/grace dates, assess maintenance only for ownership and evict a delinquent tenant after grace; items move to reclaim storage without loss or duplication. |
| A09 | Business authority | Unaffiliated resident manages a legitimate business through an agreement; hiring, assignments, wages and profit use real accounts. |
| A10 | Needs and relationships | Consume food, recover rest, accrue fatigue; directional friendship, mutual romance and roommate access persist. |
| A11 | Independent faction entry | Approach a contact or receive an offer; acceptance validates eligibility; rejection/decline does not enroll. No Role selector exists. |
| A12 | Membership compatibility | Accept an allowed dual membership; reject a prohibited pair; suspension does not bypass the check; ordinary crime does not enroll the resident. |
| A13 | Five tiers | Traverse every faction's five tiers using the required authored milestones, performance, trust and vacancies; debug rank assignment alone does not pass. |
| A14 | Leadership | Resolve authored succession/takeover; one incumbent changes, assets retain ownership, valid command rights transfer and unauthorized self-promotion fails. |
| A15 | Orders | Eligible subordinates execute follow, guard, delivery, workstation and faction tasks; unavailable/unwilling NPCs decline; cancel releases reservations. |
| A16 | Position restrictions | Police conflicts with illicit management and overlapping duty are visible; resolve through delegation/resignation or record actual misconduct. |
| A17 | Knowledge and reputation | Secret act changes no faction approval; witnessed/reported act affects only informed factions/persons once; Social Profile stays distinct. |
| A18 | Witness-based law | Undiscovered incident creates no personal response; anonymous report opens inquiry; copied reports cannot inflate confidence. |
| A19 | Identification | Corroboration advances justified stages; appearance change does not clear confirmed identity; incorrect suspect can be cleared. |
| A19a | Investigation and star phases | Demonstrate four outlined stars with unknown suspect, partial description, confirmed contact, flashing lost-contact search and separate residual Heat; no identity, debt or custody inferred from display. |
| A19b | Scene and perimeters | Officers perform witness/evidence tasks; five perimeter types are case-linked, persist or expire independently, and do not follow hidden player coordinates. |
| A19c | Recognition and associates | Independent officer awareness; friendly NPC association without automatic guilt; missing/contradictory evidence handled; recordings cannot double-count; no vehicle identification. |
| A19d | Offscreen investigation | Unload/reload a scene and resume valid tasks, evidence and assignments; no fabricated proof or duplicate obligations. |
| A20 | Police powers | Valid case permits appropriate action; invalid search/arrest is rejected or logged as allowed misconduct; evidence never becomes personal loot. |
| A21 | Pursuit and peak | Exercise tiers 1–6, lose contact and cool down; current response falls while unresolved incident peak and warrant persist. |
| A22 | Bounded dispatch | High tiers use rosters, valid entry points and tactical behavior; unavailable reserves do not generate infinite officers. |
| A23 | Heat and jurisdiction | All configured districts have distinct Heat; decay, crossing boundaries and reload never clear unrelated legal obligations. |
| A24 | Warrants and money | Fine payment settles its obligation only; serious custody survives; funded rewards are separate and unavailable as Paradiso gameplay. |
| A25 | Arrest once | Detention charges nothing; formal arrest removes cash and assesses once, pays available Checking and persists any remainder; booking does not assess again. |
| A26 | Custody destination | Tier-3 case routes to jail; tier-4 case routes to prison even after stars fall; resolved high-tier case does not contaminate a new minor arrest. |
| A27 | Jail sleep | Sleep advances world events and credits matching lawful sentence time; interruption stops at the correct boundary; reload cannot duplicate credit. |
| A28 | Facility work and sentence service | Both facilities serve active time and award fixed bonus once per passing session; modal/offline time never serves; jail sleep follows its explicit policy; prison sleep grants zero sentence credit. |
| A29 | Work failure | Failure, cancellation and interruption grant no bonus; normal active time remains served; assistance preserves duration, completion criteria and fixed credit. |
| CW01 | Kitchen | Both facility variants generate eligible tickets and correct durations/targets; exact 80% passes at target; incorrect/expired tickets reset streak; partial trays are not rewards. |
| CW02 | Laundry | Both facility variants sort, run concurrent cycles, fold and dispatch actual reserved units; full machines wait; insufficient accuracy or loads fails; no duplicate units. |
| CW03 | Cleaning | Five Jail / ten Prison unique pieces, pickup/drop/throw/direct disposal, miss recovery, bin opening and retention checks; only assigned IDs count once. |
| CW04 | Fixed credit | C/B/A/S grant identical 60/120s by facility, capped to remaining; replay, save/load and duplicate commands do not duplicate credit; no personal wages/items. |
| CW05 | Interruption | Cancel, damage, restraint, transfer, escape, death and release eligibility resolve active session; precommit prop remains at source, postcommit prop remains canonical; no bonus for unfinished activity. |
| CW06 | Availability | All three stations available independently of schedules and background NPC animations; assisted input and standard input meet identical pass requirements; pause/offline freeze timers. |
| CW07 | Persistence | Restore active ticket timers, laundry state and airborne/held/assigned props; retain personal bests, grades and cumulative stats by facility/activity/mode/version; resources and credit receipts reconcile exactly. |
| CW08 | Institutional resources | Reservations, consumption, returns and refuse sink reconcile funded kitchen, laundry and utility service units; no personal inventory or hidden money grants; NPCs cannot take player-reserved units. |
| A30 | Release | Remove issued uniform, return eligible belongings or retain overflow for reclaim; cash losses/history/unpaid fines and fees remain. |
| A31 | Escape and recapture | Both facilities offer valid opportunities; failure has consequence; escape preserves remainder; recapture adds only legitimate new obligations. |
| A32 | Pursuit death | Active Pursuing/Containment snapshot routes to correct custody; Searching alone does not; both fees apply once with cash removed once; unpaid portions survive recovery and reload. |
| A33 | Custody death | Infirmary/guarded recovery preserves facility and sentence; no new arrest fee solely for remaining incarcerated; no safehouse escape. |
| A34 | Ordinary death | Losses and protected accounts follow [§4.19.9](#sec-4-19-9); registered owned guns return to lockers; evidence items are not copied. |
| A35 | Safehouse | Change designation in person, invalidate lease and test hospital fallback; pursuit/custody overrides preference. |
| A36 | Grid geometry | Place/rotate varied rectangles; reject overlap/out-of-bounds; failed swaps preserve all placements and quantities. |
| A37 | Stack operations | Split/merge compatible lots, preserve cost basis/provenance, reject oversize or incompatible merges without mutation. |
| A38 | Bags | Equip/detach bag and transfer contents; reject nesting, self-containment and firearm bypass; lost bag resolves its contents once. |
| A39 | Hotbar | Assign five carried usable references; moved/lost/depleted items update bindings; no phantom item or remote use. |
| A40 | Automation | Employee fetches actual stock to a workstation within permissions; blocked path/full destination/unpaid agreement pauses or fails without teleportation. |
| A41 | Gun limits | Two sidearms and two longarms succeed; third of a family/fifth total fails; stored weapons cannot be selected immediately. |
| A42 | Categories | All 27 canonical models function across all nine gun classes; melee and explosives have functioning definitions and supported behaviors consistent with [§4.17.1.2](#sec-4-17-1-2); no mislabeled extra sidearm slot. Validate implemented model names, manufacturers, carry families, internal tiers and base prices against [§4.17.1.1](#sec-4-17-1-1); validate explosive prices against [§4.17.1.2](#sec-4-17-1-2) and payment routing against [§4.6.2](#sec-4-6-2). |
| A43 | Attachments and finish | Buy/install optic, suppressor, laser, upgrade and finish; model/statistics update only on the chosen instance; cancel leaves money and items unchanged. |
| A44 | Gunplay collision | Camera target behind obstruction cannot allow muzzle to shoot through it; spread/recoil/reload and ammunition conservation function. |
| A45 | Melee | Light/heavy attack, block, dodge, counter, grapple and follow-up use valid windows; interrupted/grapple-obstructed actions cleanly release participants. Test unarmed/active melee weapon eligibility, firearm/throwable exclusion, first-to-third-person transition and ordinary Melee Focus without unlock or meter cost. |
| A45a | Combat profiles | All 13 fighting types and seven proficiency levels validate; distinct seeded resident profiles persist; discipline training improves relevant competencies only; sex, occupation and rank do not grant inherent combat advantages. |
| A45b | Physical melee | Test diverse body sizes, bounded paired alignment, swept contact deduplication, misses, resistance, ground recovery, stamina/balance/injury, obstruction and external interruption. |
| A45c | Combat AI and continuity | Perception-limited decisions, adaptation, multiple opponents, surrender and de-escalation; save/load and offscreen training preserve profiles, committed outcomes and reservation integrity. |
| A46 | Injury and armor | Hit region/material/armor affect resolved damage; injuries affect capability; treatment consumes stock; no extra damage from duplicate reaction events. |
| A47 | Cover | Standing/crouched cover, traversal, lean, blind fire and aim work; destroyed/moved geometry invalidates cover safely. |
| A48 | Animation and physics | Layered aiming, draw/holster, reload, IK, hit reaction and ragdoll preserve gameplay authority; high/low frame-rate runs do not duplicate hits. |
| A49 | Combat AI | NPCs perceive, share locally, seek cover, reposition, retreat/surrender and use actual ammunition; no hidden position knowledge. |
| A50 | Focus | Unlock through progression; depletion ends slow time; save, pause, camera switch and repeated toggles do not refill or compound time scale. |
| A51 | Both cameras | Shared aim/action state, equipment, injury and feedback work in first and third person without clipping-based combat advantages. |
| A52 | HUD layout | Bottom-left minimap; top-right wanted stars and case identifiers above time/day, heart health, green cash, blue Checking, right-side gun/fist; correct contextual fade/reveal. |
| A53 | Accessible feedback | Important states have text/icon equivalents; readable scale and remapping; keyboard/controller grid and timing alternatives operate. |
| A54 | Market definitions | Six commodity definitions and 24 packaging variants; exact quantity/provenance survive transfers; commodity severity and quantity tier remain separate; production is outside world scope. |
| A54a | Package conversion | Test each capacity boundary, partial package, maximum overflow, split/downgrade, grid expansion failure and NPC transfer. Two maximum packages require two separate objects; no weight/count or cost-basis loss across save/load. |
| A54b | Valuation and evidence | Equal quoted quantities produce equal reference values regardless of partition; package changes do not reroll quotes. Valid discovery aggregates quantity across packages; concealed items do not generate knowledge, bulk alone does not establish distribution, and duplicate evidence does not duplicate fines. |
| A55 | Buying minigame | Quantity/price package consumes a finite negotiation budget; commit revalidates quote, stock, funds and grid; cancel/failure transfers nothing. |
| A56 | Selling minigame | Timed order fulfillment uses actual stock and deterministic customer request; timeout cannot partially sell or delete goods. |
| A57 | Trade interruption | Attack, range loss, expiry or access change cancels uncommitted trade; a committed trade remains committed; no two-phase half-payment. |
| A58 | Market persistence | Three dealers and six commodities, seeded quotes, finite funding, demand/supply events and known markers persist across reload. |
| A59 | Statistics | Sales consume deterministic cost-basis lots; realized profit excludes transfers and losses; retries do not duplicate achievements or totals. |
| A60 | Offscreen equivalence | Onscreen/offscreen tasks settle the same ownership/economic outcomes once; streaming midway cannot run both copies. |
| A61 | Faction operations | Offscreen funded trade, willing recruitment, bounded skirmish and local-control change occur; budgets/cooldowns constrain them. |
| A62 | Protected story actors | Protected leaders recover without duplicate property; major succession cannot occur as an unobserved random operation. |
| A63 | Mission reservations | Authored mission reserves eligible actors/location; unrelated operations defer or reroute; existing known combat cannot be erased to begin a mission. |
| A64 | Mission failure/retry | Rewards settle once; failure leaves genuine consequences; checkpoint restoration restores all included state coherently. |
| A65 | Appearance services | Garment/grooming/tattoo preview and payment reconcile; owned outfit presets reference real items; missing garments never respawn for a preset. |
| A66 | Medical work | Qualified employee/player consumes clinic stock, treats eligible patient and receives funded pay without police powers. |
| A67 | Save and recovery | Resume membership, jobs, combat-safe state, bags, cases, prison time, reservations and stock with identical authoritative values. |
| A68 | Engine reuse | Independent Astratto build, DarkProject dependency, preserved ProjectRPG baseline and audited reused assets/interiors. |
| A69 | Economy/time soak | At least three in-game days including sleep, wages, imports, market events and custody: no hidden goods, negative money, duplicate tasks or runaway closures. |
| A70 | Integrated life | Earn, rent, customize, join, promote, command, fight, trade, incur prison, labor to release and resume life in one save without manual repair. |
| A71 | Migration | Supported legacy scenario converts Roles into memberships/jobs without granting incompatible authority or losing property; invalid data produces an explicit migration error. |

Run focused checks after relevant milestones and retain regression coverage for transactions, custody and persistence. Before complete initial game acceptance, run A01–A71, P01–P15, B01–B12, K01–K15 and the [§7.2.3](#sec-7-2-3)–[§7.2.4](#sec-7-2-4) gates against the integrated build and record failures, configuration, seed and observed outcome. Visual/feel checks require playtesting in addition to automated assertions.

<a id="sec-7-2-2"></a>
#### 7.2.2. Response, medical and food behavior contracts

| ID | Acceptance scenario |
|---|---|
| P01 | F direct interaction throughout world; RMB focus uses F positive/E negative, no duplicate direct E binding. |
| P02 | Confirm one-star simple assault, two-star aggravated assault/civilian murder, three-star law-enforcement murder; unwitnessed crime does not create immediate personal stars. |
| P03 | Varied authorized rosters per [§4.19.8.1](#sec-4-19-8-1) (Paradise City 16, Scab City 12, Rockmore 9, Suerte 7) and per-county sheriff offices (Tropica five, Chabola four, Rocosa three, Paramo three); Regional Tactical Team drawn from city rosters; vacancies and unavailable staff reduce capacity. |
| P04 | Demonstrate all six response profiles, surrender, investigation without identification, coordinated tasks and exhausted roster without duplicate spawns. |
| P05 | Report injury, dispatch actual EMT, treat player for exactly $25 and restore full Health once; interrupt before commit and verify no charge or heal. |
| P06 | Order each of eight food SKUs from menu; physical handover, full-consumption effect, partial consumption/drop/throw and no repeated buff after reload. |
| P07 | Greet, tip $10 and register encounter; actual sales/float and capacity constrain transfer, including empty register. |
| P08 | Equip Pinstripe, Police, Regional Tactical and Military garments; department variants render correctly and stolen clothing grants no permission. |
| P09 | Save/load during active response, medical call and food consumption; reconstruct assignments and progress without replaying commits. |
| P10 | Commit each O10–O19 offense through playable systems; verify its name, initial response, acquired evidence and lawful negative control. |
| P11 | Verify supersession for assault/murder, robbery/larceny/menacing, burglary/trespass, embezzlement/larceny, evidence tampering/mischief/obstruction and distribution/possession; distinct acts remain distinct. |
| P12 | Observe routine patrol, dispatch, uncertain identification, voluntary contact, surrender, restraint and scene closure with visible animation/audio cues and valid authority. |
| P13 | Compare regular and Regional Tactical encounters; verify team acknowledgment, distinct objectives, task reassignment, actual equipment, exhaustion and finite roster. |
| P14 | Lose contact, observe search and return to duty; test mistaken identity, no hidden tracking, medical handoff and no automatic lethal force at high stars. |
| P15 | Save/load active offense classification, task acknowledgment and interrupted restraint; preserve case history, no duplicate charge or assignment; verify historical migration. |

<a id="sec-7-2-3"></a>
#### 7.2.3. Career, labor and public-finance behavior contracts

| ID | Test | Required observable outcome |
|---|---|---|
| F01 | Organization catalog | Exactly four formal factions: Law Enforcement, Union, Italian Mafia and Government; Military is separately joinable as a service. Independent employment and crime remain available without enrollment. No obsolete faction offers, rank ladders or markers. |
| F02 | Progression | All 25 tiers reachable through five entry sequences and 20 promotion milestones with valid vacancy/authority; Union presidency uses authorized succession and Government presidency requires the authored election. |
| F03 | Union wages | $180 base yields $189 gross/$178 net for eligible active member and $180 gross/$169 net for nonmember; employer funds gross; rank does not stack bonus. |
| F04 | Status and conflicts | Suspension/resignation removes future benefit; already earned snapshots persist; all incompatible public-career pairs, public-career/Union or Mafia pairs, and simultaneous Union/Mafia executive posts rejected without losing history. |
| E01 | Tax settlement | 6% income and 3% sales tax post exactly once; cash/Checking retail tax and payroll postings reconcile source/destination; rejected purchases move neither goods nor money. |
| E02 | Public allocation | Tax receipts enter the actual government treasury, then authorized police, civic and Military operating accounts; departmental expenditures draw available funds, not private or fabricated money. |
| E03 | Payroll stress | Underfunded or capacity-blocked wages preserve unpaid gross claim and frozen eligibility; partial settlement, tax rounding and subsequent collection reconcile to total earned amount. |
| E04 | Funding provenance | Outside appropriations and starting reserves are explicit ledger sources; protected essential services survive low local revenue without undeclared supply creation. |
| E05 | Purpose-based routing | $960 taxable purchase totals $989; $980 totals $1,009; either lawful retail method succeeds with sufficient funds. Illicit and informal transactions are cash-only; title transfer uses Checking. Exempt transactions incur no sales tax. |
| W01 | Labor dispute | Consenting workers and representative resolve a real wage claim; a voluntary stoppage changes actual schedules and derived service coverage; no automatic closure or legal grounds. |
| W02 | Shared workplace | One business supports ordinary employment, Union representation, family commercial interest and independent lawful police response without duplicate stores, funds, tasks or faction permissions. |
| W03 | Department operation | Budget pressure visibly defers discretionary activity; protected roster/response, emergency treatment and custody remain available; fines do not fund officer rewards. |
| W04 | Character continuity | Leaders and members have recognizable headquarters, routines, authored dialogue and relationships outside missions; known consequences persist through visible/offscreen transitions. |
| S01 | Save/reload | Payroll, tax, allocations, claims, contributions, budget commitments and collective actions persist; interruption, retries or reload cannot duplicate postings or restore withdrawn consent. |
| S02 | Migration | Legacy memberships, offers and orders retire without granting replacement rank or duplicating property; valid personal/estate assets and obligations reconcile before committing. |

The following rules describe integrated gameplay outcomes.

<a id="sec-7-2-4"></a>
#### 7.2.4. Personality behavior contracts

The following rules describe integrated gameplay outcomes.

| ID | Test | Resulting behavior |
|---|---|---|
| PS01 | Catalog and generation | All 19 distinct temperament records and 18 motivation slots validate; all 19 are assigned and each profile’s bias changes its eligible objective score; all 18 slots have an observable update and decision consumer; authored residents retain overrides and seeded ordinary residents remain stable across reload. |
| PS02 | Identity independence | Same descriptor/different personality and different descriptor/shared temperament both occur; changing job, rank or clothing does not reroll personality or grant authority. |
| PS03 | KLASP descriptors | Unknown resident displays observable descriptor; credible introduction resolves nickname only for informed observers; off-duty/hidden affiliation, mistaken identity and stolen uniform do not disclose private facts or grant authority. |
| PS04 | Event perception | Sight, hearing, obstruction and confidence resolve separately; duplicate event delivery adds fear once; sound without identity cannot create a confirmed suspect. |
| PS05 | Fear curves | Default/Aggro at 20 meters High produce .60/.30 and at 40 meters .45/.225 at confidence 1 before clamping; test all knots, Low, out-of-range, interpolation and saturation. |
| PS06 | Continuous response | All four controllers use configured priority, entry receipt, distance rates, caps and decay; no repeated entry pulse, no simultaneous fallback decay, and no lost fear at transition. |
| PS07 | Motivation persistence | Slot 11 from 1 reaches zero after 370/approximately 513.33 configured seconds for standard/player-directed entries under quiet conditions; all other active channels, pause, Focus, sleep and save/load obey their timing policy. |
| PS08 | Discretionary response | Temperament and context change valid objectives; zero fight/flee dispositions do not prevent justified defense/retreat; stable ties, commitment and interruption prevent oscillation or reroll exploits. |
| PS09 | Flee feasibility | Base weights and hide modifier validate; unavailable routes/vehicle/traffic excluded; blocked exit gives a valid fallback; route never bypasses access, injury or geometry. |
| PS10 | Social escalation | Perceived lingering and repeated antagonism produce gradual, varied acknowledgment/warning/withdrawal; immediate danger interrupts, separation and accepted apology de-escalate; single greeting/lock-on is not automatic hostility. |
| PS11 | Memory and adaptation | Significant experiences persist and apply bounded learned change once; ordinary experience never rewrites core definition; authored change has a receipt and preserves identity, lawful obligations and relationship history. |
| PS12 | Group and consent | Allies respond to shared observations, not private motives; refusal, voluntary Union participation, Mafia loyalty and authorized police coordination use existing contracts; no duplicate evidence. |
| PS13 | Witness and combat integration | Witness can retreat, report or fail/interruption without fabricated delivery; actual reports use provenance and dispatch; police response floors and surrender/medical handling remain valid; no free equipment or damage bonuses. |
| PS14 | Everyday life | Needs and motivations select eligible activities and interrupt/resume actual shifts; reservations, funded work/food, access and wages remain correct, including closed/occupied alternatives. |
| PS15 | Priority and streaming | Schedule hysteresis and importance factors resolve; lock-on increases priority only; required offscreen/important tasks cannot starve; stream/save preserves owner, active state, draw, progress and reservation. |
| PS16 | Integrated release | Compare loaded and offscreen seeded scenario outcomes, scoped knowledge and reconciled ledgers; profile full roster, crowded encounters, active dispatch, sleep and reload under the configured simulation budget; no missing behavior or manual state repair. |

Required release evidence: configuration version report, seed manifest, automated boundary/decay/eligibility tests, replayable event traces, paired loaded/offscreen scenario logs, KLASP and presentation checks, cross-system invariant reconciliation and measured performance. Run 30 fixed-seed trials per temperament with identical feasible contexts; verify distinct bias behavior by paired comparisons, not by assuming global probabilities.

<a id="sec-7-2-5"></a>
#### 7.2.5. Government and Military behavior contracts

| ID | Test | Required observable outcome |
|---|---|---|
| GM01 | Catalog and population | Exactly four formal factions, one separately joinable Military service, 25 total tier definitions, seven initial Government and 50 initial Military personnel, 499 initial NPC residents plus the player (500 total); five entry sequences and 20 promotions. |
| GM02 | Compatibility | Reject every Government/Military/Law Enforcement pair and each public-career/Union or Mafia pair, including suspended records; allow independent jobs and existing permitted Union/Mafia combination only under its rules. |
| GM03 | Presidential election | Qualified Vice President completes authored objectives, contests eligible NPC, records five ballots once; win at three or more transfers President authority, loss retains Vice President, no automatic recurring term; save/reload cannot reroll. |
| GM04 | Executive limits | Funded prospective allocations and public improvement succeed, unauthorized spending, self-approval, case erasure, unlawful private access and arbitrary emergency cancellation fail. Acting executive does not acquire permanent rank. |
| GM05 | Military career | Enlist in vacant post, complete routine duty, training and four promotion milestones without requiring a six-star event; verify real salary, uniform/equipment and authorized appointment. Full roster refuses a 51st post; authored voluntary retirement can open a post. |
| GM06 | Weekly replacements | In a fixture without other eligible local applicants, lose 13 NPC soldiers; 37 occupied posts persist until Sunday 06:00. Enlist one eligible resident before boundary, then admit 12 declared new residents into free island slots, restoring 50. Reload before/after boundary, simulate sleep crossing, and verify no duplicated arrival or revived identity. Full roster admits zero; a full-island retirement vacancy uses eligible local recruitment or defers external intake. |
| GM07 | Roster and readiness | Injured soldier remains an occupied post but is unavailable; departure vacates; player recovery does not duplicate player or create replacement. Test funded 50-vacancy and 49-vacancy intake fixtures with sufficient population capacity separately from full-island capacity deferral. |
| GM08 | Six-star dispatch | Stars 0–5 never allocate Military pursuit. Valid six-star emergency permits up to 35 from 50, retains 15, shares ceiling across cases, permits at most 25 from 40 occupied, and zero at 15 or fewer. No instant casualty replacement; valid tier persists if resources run out. |
| GM09 | Custody and recall | Military support hands apprehended person to qualified police, retains existing prison route and 20-minute initial sentence, no extra fee or case. Resolve/downgrade emergency, recall units once, preserve losses and costs. Suspect player cannot command their own response. |
| GM10 | Public funding | One shift each for full Military and Government rosters costs $12,350 gross, $747 withholding, $11,603 net; no Union bonus. Reconcile daily appropriations, 70/30 tax split, three-day reserve and maximum funded Sunday intake; no discretionary raid on protected funds. |
| GM11 | Facilities and living simulation | Government office, election chamber, base, barracks, armory, training, depot and arrival terminal accessible as authorized; all personnel persist with needs, schedules, equipment, identity and knowledge across streamed/offscreen execution. |
| GM12 | Migration and persistence | Migrate a compatible legacy save once, retain all economy and legal state, seed only declared new people/assets/funding, preserve existing memberships, initialize clock/roster/election/dispatch records; reloading cannot duplicate any event or alter financial history. |

<a id="sec-7-2-6"></a>
#### 7.2.6. Case, equipment and resident behavior contracts

| ID | Test and pass requirement |
|---|---|
| AI01 | Routine roster reaches 6/2/2 targets when fully eligible; patrol, reserve, station and off-duty tasks share real IDs; staffing shortages and cadet supervision respected. |
| AI02 | An urgent alarm creates a dispatch assignment, visible run when able, actual path travel and reassessment; blocked path or fatigue yields reason-coded fallback; hidden player movement does not affect dispatch. |
| AI03 | Witness interview, CCTV review, physical evidence custody, candidate clearance and NPC crime resolution work both visible and offscreen, with no fabricated proof. |
| AI04 | Case-linked perimeters visibly activate, show partial coverage, update and expire; civilians obey valid access rules, essential paths remain; no hidden-coordinate tracking. |
| AI05 | At four-plus stars with legal grounds, Regional Tactical executes authored coordinated building objectives and search animations; invalid authorization, blocked objectives, civilian aid, surrender, casualties and recall resolve without stale tasks. |
| AI06 | Finite fictional gas effect consumes actual issued stock once; scoped effect and protection work; no detection cheat, stale effect or unauthorized use. |
| AI07 | Unknown offender closure clears all operational identifiers and rejects delayed/replayed/cross-case recognition; confirmed cases, separate offenders, unrelated obligations and anonymous district Heat remain valid. |
| AI08 | Clothing/mask/eyewear changes and separation alter live matches only; uncollected recording deletion works, acquired evidence remains until applicable closure; HUD never reveals secret facts. |
| AI09 | Ambient presentation from the 500-person pool: target 30, maximum 50, off-camera binding, time/zone density, interaction pinning, promotion, departure, death and economic grant conservation; no anonymous faction reserves. |
| AI10 | Both custody facilities support KLASP, meals, rest, all three facility work activities, discharge, failed escape and successful escape; escaped status persists across traversal and reload without teleport or sentence service. |
| AI11 | Lethal police encounter commits death and ragdoll/monochrome/DEAD before custody respawn; nonlethal surrender does not kill. Fugitive active pursuit death returns to custody; other fugitive death uses home/hospital with outstanding sentence intact, no recapture fee. |
| AI12 | Destroyed objects remove stale collision, navigation and cover; save/load and blocked interactions respect resulting state. |
| AI13 | All 27 firearms tested individually for distinct reload, audio, grips, interruption, ammo conservation and both cameras. Wheel G drop animates and moves one instance; locker recall reconciles eligible guns only; concurrent pickup/seizure never duplicates. |
| AI14 | Armed/holstered KLASP glyphs never show ammo; modal input isolation, distinct container views, phone viewing pose, wanted-top-right HUD and accessible controls all work. |
| AI15 | All hair/facial-hair definitions, masks and supported wardrobe combinations render and persist correctly; all required movement profiles blend without visible defects. |
| AI16 | Ten Mafia members are part of the initial civilian allocation in [§4.11](#sec-4-11), all ranks staffed, HQ and authored Don Vito work under [§3.1.1](#sec-3-1-1); recruitment expands through real residents; headquarters and resident IDs remain data-driven. |
| AI17 | Six-star Military limit, Sunday replacement, election, taxes, banking, paid fees and all economic/organizational invariants pass unchanged alongside new AI. |
| AI18 | Game systems use stable facility and resident IDs rather than literal map coordinates; generic engine capabilities remain independent of gameplay state. |

**Visual and presentation standard:** All visible world materials use a polished 64×64 texel aesthetic: original material tiles, consistent pixel density and intentional palette. Larger atlases may pack those tiles. UI, lightmaps, technical masks and render targets use appropriate higher resolution. Finished modern assets, distinct weapon animations/audio, coherent clipping and contextual prompts apply in both cameras, day/night, interiors, custody and combat.

<a id="sec-7-2-7"></a>
#### 7.2.7. Integrated clock, island, economy and recurring-character contracts

These acceptance scenarios complement the existing feature contracts and use the current configuration; legacy save fixtures retain their saved values until compatibility conversion completes.

| ID | Scenario and required result |
|---|---|
| R01 | Advance 5,760 real seconds at scale 1 with no sleep/pause: exactly 24 world hours pass. At .75 social scale, ten real minutes advance 112.5 world minutes; at Focus .35 they advance 52.5. Modal pause and offline time advance none. Policy exit restores current eligibility, not a stale scale. |
| R02 | At a dense social hub slow action/world together; distant wages, weather and appointments use the same elapsed time. Weapon selector suspends Focus; entering danger releases social dilation. Custody credit stays in its unscaled domain. Defeat/mission completion reevaluates narrative without adding time or another hourly operation. |
| R03 | Complete a standard 1,536-action-second $170 shift: settle $160 non-Union net or $168 Union net once. Replay partial settlements and pause/dilation transitions; no extra earnings. An unavailable or sleeping worker earns no absent-player shift. |
| R04 | Standard rent charges $420 at signing and every seven world days; standard shop lease $1,400. Owner invoices seven days after acquisition total $140 residence/$420 commercial, combined $560. Verify all five lot itemizations, notice/grace, debtor preservation and no tenant/owner double charge. |
| R05 | Seven funded baseline shifts yield $1,120 net; $420 rent plus 21 individually purchased $12 Taco Meals and 21 $14 Burger Meals leave $154. Confirm tax rounding, stock sourcing and wages from real employers. This is an affordability fixture, not a guaranteed player outcome. Weekly sinking reserves block premature business distributions without moving money. |
| R06 | Simulate 500 living people including player for seven world days with shifts, needs, meals, supplier imports, custody and emergencies. Reconcile sources/sinks, staff coverage, shortages and protected reserves. Reject a 501st admission; retirement inside the island frees a post but no population slot; genuine departure frees a slot and preserves history. Optional ambient binds do not change population or wealth. |
| R07 | Verify the world and development scope in [§3.1.1](#sec-3-1-1) and the new-game roster in [§4.11](#sec-4-11); each county has a city department and separate sheriff station; no duplicate identity or fourfold Military. |
| R08 | At four stars Sheriff pursuit is unavailable; at five/six the actual Sheriff or qualified acting command joins within the county Sheriff cap (Tropica 3, Chabola 3, Rocosa 2, Paramo 2) across incidents, retaining the county minimum in [§4.19.8.1.1](#sec-4-19-8-1-1). Respect city limits, island Law Enforcement pursuit cap 28 and Military cap 35. A suspect Sheriff loses conflicted authority; no instant replacement. |
| R09 | Cross a district/county boundary while pursued: one case and penalty lineage survives, actual units hand off, no stacked stars or erased warrant. Unavailable agencies cannot supply responders. Weather affects acquired visibility equally without deleting known identity or evidence. |
| R10 | Save/load mid-weather transition, mid-sleep catch-up and at the Sunday intake boundary: preserve draw, state, ordered events and wetness. Shelter selection requires actual access; closed/occupied shelter yields a valid alternate or retained task. No storm damage, exposure meter or unsupported snow appears. |
| R11 | Significant conflict tags the existing person for the director; ordinary unrelated shopping leaves social simulation unchanged. Faction membership never rerolls temperament. One betrayal event produces one relationship outcome and one significance gain despite forwarded reports. Memory compaction preserves debts, evidence and promises. |
| R12 | NPC earns equivalent rank milestone, thresholds and authorized vacancy, then advances once; unqualified winner of a fight does not. Player still needs authored milestone. Eligible NPC succession rebinds remaining progression and permissions; reserved critical story actors remain protected. |
| R13 | A two-marker control outcome respects county/day and marker cooldowns, participant resources, civilian floor and autonomous fatality cap. It changes configured influence only, leaving private titles, bank balances and lawful jurisdiction intact. A faction cannot be eliminated. |
| R14 | Recoverable rival receives actual treatment and later returns with the same ID, equipment and compatible healed scar; dead rival never returns. Prisoner must be lawfully released or really escape. No survival roll is rerun by saving, significance or director demand. |
| R15 | Director schedules a known eligible rival with real travel, maximum 24 queued/one major active/four activations per day. Distant unavailable actors defer; already-loaded actors bind without cloning. Skip/interruption preserves actions and damage; no forced player response or cinematic invulnerability. |
| R16 | Recruit consenting former rival under a personal agreement; paid work reserves real funds. Unlock 1/2/3 personal assignment caps from distinct outcomes. Combined player orders never exceed six or double-assign a resident. Refusal, resignation, earned wages and inventory survive reload. |
| R17 | An eligible betrayal uses actual known motive, one saved draw and bounded opportunity. It revokes only agreement access; actual stolen/withheld items and lawful consequences persist. Qualified informed ally can rescue only after feasible travel, not spawn beside the player. |
| R18 | Migrate compatible legacy save fixtures: keep current time, money, active shift terms, old billing transition stub, case peaks, dead identities and player progress. Next weekly period uses new amounts without overlap; retry makes no new arrivals, taxes, pay, Sheriff authorizations or grants. |
| R19 | Stream an abstract conflict into view at its revision boundary: one owner executes, one draw/outcome persists, costs/observations remain equivalent. No narrative importance bonus changes victory odds or private facts. Maintain emergency-task priority with all 500 schedules present. |
| R20 | UI exposes only known/authorized hierarchy, history and last-known location through existing journal/six apps. Personal crew tools confer no institution authority; unknown loyalty, weaknesses, schedules and private affinity stay undisclosed. County names, district names and climate presentation use original setting descriptions. |

Performance acceptance requires measured profiling on the project's target hardware after engine audit: 500 persisted life/schedule records, no all-pairs per-frame queries, bounded narrative/history queues, stable offscreen catch-up and no missed critical events under simultaneous city/Sheriff/Military response. Do not claim a frame-rate target without the platform budget. A performance fallback reduces optional visual detail and narrative review throughput, never deletes people, funds, evidence, due Bills or mandatory service tasks.

<a id="sec-7-2-8"></a>
#### 7.2.8. Additional System Validation

| ID | Gate | Required outcome |
|---|---|---|
| C01 | Integer money | All persisted money fields, item values, fees, cost bases, claims, receipts and allocations are integers. Round $180 Union base to $189 gross, $11 tax, $178 net; $10 eligible base yields $1 Union adjustment and $1 withholding; $50 retail yields $2 tax. Reject fractional monetary API input and overflow. |
| C02 | Routing and partition | $971 taxable subtotal totals $1,000 and either lawful retail tender is valid. Split a $101 cost lot of three units into allocations $34/$33/$34; recombine with no loss. Partial wage collection produces same cumulative tax as full settlement. |
| C03 | Funding | Reserve covers three days of scheduled essential commitments, appropriation posts once per scheduled day, weekly review is prospective, no shortage-triggered credit. Reconcile cash, bank liabilities and treasury across seven world days. |
| C04 | Residential title | Buy the funded residential unit, designate safehouse, store possessions, save/reload, transfer title without duplicating money or items and apply the correct fallback spawn. |
| C05 | Pet | Adopt the pet once, feed with actual inventory, advance hunger/bond, save/reload, change home access without duplicating the pet. |
| C06 | Elective player activities and contextual features | Complete or skip tutorial; complete a funded workplace intervention, casino game, message reply, both camera filters, combined security panel, bulk pickup, cover-tag tests, jewelry equip, clothing preview and a Focus unlock. Test each cancellation and persistence path. |
| C07 | Personality completeness | All 19 temperament profiles have distinct configuration tuples; verify their utility adjustments in matched eligible contexts; trigger, decay and consume each of 18 motivation channels, including work drive, social drive and curiosity. No unused temperament or motivation fields. |
| C08 | Configuration completeness | Validate all required content, per-feature numeric configuration, deterministic selection rules and successful/failure branches. No missing required feature, stale superseded rule, external creative citation or fractional monetary display. |
| C09 | Bank opening and withdrawals | Both accounts begin unopened. Checking opens at staffed teller for $50 Pocket Cash, balance $0; no ATM opening; retry does not charge twice. Savings requires opened Checking and $500 available, opens with $500 balance; ATM accepts Savings deposits but not withdrawal; staffed teller withdrawal retains account at $0. |
| C10 | Unrestricted Checking | Credit funded balances above $25,000 and $2,000,000 without progression checks; reject technical overflow atomically; preserve cash cap and actual ATM reserve. |
| C11 | Fees and repayment | With $120 Checking and $400 Savings, linked death/arrest assesses $100 and $150, pays $100 then $20, leaves $130 arrest obligation, preserves Savings and loses carried cash once. Reload/retry changes nothing; later explicit funded repayment closes only that obligation. |
| C12 | Payment methods | Confirm lawful retail by either method at $989, $1,000 and $1,009; reject selected insufficient source without fallback or split tender. Reject bank payment for informal/illicit trade and cash title purchase; confirm tax and seller receipts on both lawful retail routes. |
| C13 | Ownership costs | Initial rent, subsequent due dates, grace and eviction follow [§4.6.6](#sec-4-6-6); each owned lot generates one itemized Bills invoice per period; payment transfers the full total once, with no separate upkeep assessment; overdue Bills do not remove title; transfer preserves original debtor’s assessed invoices. |
| C14 | Business reserves | Fund operating capital without recording revenue, pay wages and expenses from entity funds, block distribution below reserve or profit limit, then transfer funded eligible profit to owner Checking without double-counting. |
| C15 | Appraisal | With $100 reference and 50 condition, funded shop offer is $30 and resale base $43; retail sales tax is $1. Reject unsupported or ineligible items and insufficient budget, keep quote stable, preserve provenance. |
| C16 | Financial reporting | Reconcile net worth by canonical asset/obligation IDs including business equity once; negative net worth allowed in derived estimate, not account balances. Transfers do not increase lifetime earnings; reverse a receipt once; edit named goals without money movement; notifications and metadata persist. |
| C17 | Migration | Preserve balances and already-open Savings without a new opening debit; remove old caps, cancel stale pending routes, keep historical fee outcomes, initialize Bills prospectively and reconcile totals on repeated migration. |

<a id="sec-7-2-9"></a>
#### 7.2.9. Gambling and Casino Validation

| ID | Gate | Required outcome |
|---|---|---|
| G01 | Complete catalog | DevMap and Paradiso provide all ten casino configurations, Italian Lottery and retained even/odd; each supports two distinct authentic GUI versions and complete rules/help/exit states. |
| G02 | GUI equivalence | Replay identical seed/actions through Casino and Street skins in first/third person; game state, permitted knowledge, ledger and decisions identical; physical seat retained, accessibility navigation usable, no generic recolor accepted. |
| G03 | Slots | Enumerate Classic returns (5,856/8,000); verify Video lines/wild/scatter/free-spin limits and expected return; jackpot reserve, shared pool, reset failure and NPC win settle once; no auto-wager. |
| G04 | Three Card Poker | Test qualification, fold with Pair Plus, all hand ranks, ties, bonuses and insufficient Play funds; reserve all possible payout exposure. |
| G05 | Hold'em | Six actual residents, heads-up blinds, legal betting and short all-in reopening, multi-tier side pots, folded contributions, uncalled excess, ties/odd dollars, capped fee, funded tournament and exits. NPC decision projection excludes hidden cards. |
| G06 | Blackjack | Natural vs nonnatural, soft/hard Ace, 3:2 integer rounding, split/double, split aces, bust/push, dealer 17, shoe exhaustion, saved discard and timeout. |
| G07 | Dominoes | All 28 unique tiles; draw/block/partnership, legal ends, blocked tie, target scoring, free play and pooled stake settlement. |
| G08 | Roulette | Enumerate all 37 pockets and every supported bet geometry; zero outside losses; multiple participants share one result; informal even/odd unchanged. |
| G09 | Craps | Exhaustively test dice pairs, come-out/point/7-out, Don't Pass 12 push, Come points, Field/Place/Odds, contract persistence and shooter departure. |
| G10 | Baccarat | Enumerate third-card decisions, naturals, tie pushes and integer Banker payout; shared shoe and round. |
| G11 | Casino economy | Buy/redeem chips 1:1; preserve issuer and liability across sale/closure; test cap overflow, insufficient till, concurrent reservations, jackpot and claims; reconcile money without counting chips twice. |
| G12 | Ownership and labor | Acquire transferable casino, equip, hire, schedule, personally work cashier/dealer, delegate, repair, suspend and reopen, pay wages/tax and distribute only available realized profit. No permission or capital duplication. |
| G13 | Living world | Seven-world-day stress test with 500 residents, actual schedules and discretionary budgets; compare observed/offscreen outcomes and ledger, preserve essential labor, no invented customers. |
| G14 | Italian Lottery | Buy funded ticket, reject overexposure, close sales, draw once at 20:00, redeem once, retain unpaid funded claims, test cancellation and ticket ownership. |
| G15 | Faction and law | Authorized faction assignment and legitimate casino ownership obey membership/permissions; actual evidence required for configured offenses; no automatic Heat or hidden knowledge. |
| G16 | Persistence and interruption | Save/reload at each committed boundary; danger, custody, closure, staff loss, streaming and repeated commands do not reroll, duplicate funds, reveal private cards or trap avatar. Migrate legacy rounds once under saved rules. |

<a id="sec-7-2-10"></a>
#### 7.2.10. Sports and Recreation Validation

| ID | Gate | Required outcome |
|---|---|---|
| R01 | Catalog | All eleven playable in DevMap and Paradiso, actual access, station capacity, equipment, instructions, controls, score/results/replay and safe exit. |
| R02 | Basketball | Dribble, early/perfect/late release, rim/backboard miss, downward crossing once, retrieval, timed challenge and record. |
| R03 | Bowling | Five/ten frames, perfect 150/300, spare/strike bonuses, foul/gutter, standing pins, steering, NPC turn and cap. |
| R04 | Pool | Break/rerack, group selection, legal pots, English, scratch, ball-in-hand, called eight, timeout and draw. |
| R05 | Darts | Every sector/ring, focus once, bust restore, double checkout, solo and NPC, cap and timeout. |
| R06 | Golf | All nine holes, club and lie effects, timing, wind/spin, slope, cup lip-out, penalties, pickup, score and cap. |
| R07 | Miniature golf | All nine holes, bank/ramp/moving obstacle, reset, power, cup capture, score and cap. |
| R08 | Tennis | All four shots, serve timing, faults/let, net/line/bounce, deuce/advantage, tiebreak, sets, NPC difficulty and cap. |
| R09 | Cage fighting | 18 distinct eligible opponents, six rounds, 25% recovery, nonlethal defeat, surrender, $4,000 funded settlement once. |
| R10 | Wrestling | Grapple range, reversal, struggle, takedown, pin escape, two falls, boundary reset and paired animation cleanup. |
| R11 | Fishing | Bait/lure, cast, bite timing, hook, resistance, break/slack, retain/release, full grid and finite population. |
| R12 | Hunting | Tutorial, tracking, call cooldown, finite wildlife, quality, photo eligibility, funded claim dedup and milestones. |
| R13 | Integration | NPC schedule and 500-person cap, fees/tax, original payer refund, weather, pause, death/custody, camera/input restoration and save/reload at committed boundaries; no duplicate score, gear, catch or payment. |
| R14 | Performance/accessibility | Variable frame rates, remapped keyboard/controller, reduced motion/color alternatives, deterministic fixed-step replay and seven-day offscreen resource reconciliation. |

<a id="sec-7-3"></a>
### 7.3. Diagnostics and Content Validation

Provide inspectors for resident identity/memberships/agreements, effective permissions, inventory occupancy/containment, ledger postings, tax assessments and wage eligibility/claim snapshots, appropriation provenance and public reserves, labor agreements and consent, case evidence/peaks, custody seconds/credits, task reservations, mission state and active time-scale ownership. Event traces should answer: which command changed this value, why, and which source funded it?

Scenario validation additionally requires all [§4.20.5](#sec-4-20-5) building and security checks. Scenario validation requires exactly four formal faction ladders (20 tier definitions) plus one Military service ladder (five tier definitions), canonical tax and Union wage policies, valid employer eligibility and public budget/appropriation references, protected reserve checks, at least one valid route to each promotion, compatible membership definitions, funded organizations, reachable essential services, valid rig/attachment data, supported weapon categories, legal destination mapping, three funded dealers, six commodities and valid mission actors. Detect missing sources, prices ≤0 (except explicitly free activities), illegal grid dimensions and rewards without payer/source before play. Validate all eleven recreation definitions, venue/gear references, collision geometry, timers, NPC eligibility, wildlife caps, funded claims and activity cleanup under §4.22. Validate every gambling definition, two complete GUI skins, paytables, maximum payout exposure, venue/seat and equipment references, seeded random distributions, issuer liability and actual staffing/funding under [§4.21](#sec-4-21).

<a id="sec-7-4"></a>
### 7.4. Design Queries

The following unresolved design questions require clarification. A review item is not an alternate rule; the cited requirements remain in place.

| ID | Question | References |
|---|---|---|
| Q02 | Regional Tactical Team: eight qualified officers plus a dual-role commander is described, but the full team is also described as eight. Is the commander included in the eight-person cap? | [§4.19.8.1](#sec-4-19-8-1); [§4.19.1](#sec-4-19-1); [§6.3.2](#sec-6-3-2) |
| Q03 | Creation acceptance test A01 says three name fields only; character creation includes body, face, hair and facial-hair selection. Is “only” limited to name/identity input? | [§4.1](#sec-4-1); [§7.2.1](#sec-7-2-1) |

This register identifies open design questions and is not an exhaustive consistency validation.
