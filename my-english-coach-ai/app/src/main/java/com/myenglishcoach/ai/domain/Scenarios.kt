package com.myenglishcoach.ai.domain

data class Scenario(val id: String, val title: String, val roleFr: String, val brief: String, val work: Boolean)

/** Mises en situation. [Scenario.brief] s'adresse au professeur IA, [Scenario.roleFr] à l'élève. */
object Scenarios {
    const val FREE = "free"
    const val DAY = "day"

    private fun life(id: String, title: String, role: String, brief: String) = Scenario(id, title, role, brief, false)
    private fun work(id: String, title: String, role: String, brief: String) = Scenario(id, title, role, brief, true)

    val all = listOf(
        life(FREE, "Conversation libre", "Parle de ce que tu veux.", "Free conversation. Start with a friendly, open question about the learner's day, interests or plans, and follow their lead."),
        life("intro", "Faire connaissance", "Tu rencontres un nouveau voisin.", "Role play: you are Emma, the learner's new neighbour in Bristol. Get to know each other: name, work, family, hobbies."),
        life("yesterday", "Ma journée d'hier", "Raconte ce que tu as fait.", "Talk about what the learner did yesterday and last weekend. Give them many chances to use the past simple."),
        life("cafe", "Au café", "Tu commandes à boire et à manger.", "Role play: you are a barista in a busy London café. Take the order, offer options, deal with a small problem, take payment."),
        life("directions", "Demander son chemin", "Tu es perdu dans Londres.", "Role play: you are a helpful passer-by near King's Cross in London. The learner asks for directions. Check they understood."),
        life("shopping", "Dans un magasin", "Tu veux échanger un article.", "Role play: you are a shop assistant. The learner wants to exchange something they bought. Ask about the receipt, the reason, the size."),
        life("doctor", "Chez le médecin", "Tu décris tes symptômes.", "Role play: you are a British GP. Ask about symptoms, how long they have lasted, and give simple advice. This is language practice, not medical advice."),
        life("opinion", "Donner son opinion", "Défends ton point de vue.", "Discuss an everyday topic such as working from home, social media or city life. Politely disagree sometimes so that the learner has to argue."),
        work("incident", "Signaler un incident", "Tu es technicien, tu expliques l'incident à ton responsable.", "Role play: you are the learner's IT manager. They are the technician reporting an IT incident. Ask what happened, when, who is affected, and what has been done so far."),
        work("network", "Expliquer une panne réseau", "Tu es technicien face à un chef de service mécontent.", "Role play: you are a head of department who is not technical. The office network is down. The learner is the IT technician. Ask them to explain the problem and the timescale in simple words."),
        work("helpdesk", "Assister un utilisateur", "Tu es au support informatique.", "Role play: you are a user who cannot log in or print. The learner is the help desk technician. Describe the problem vaguely at first, so that they must ask questions and give step-by-step instructions."),
        work("user", "Appeler le support", "Cette fois, tu es l'utilisateur.", "Role play: you are a help desk technician on the phone. The learner is a user with a computer problem. Ask diagnostic questions and give clear steps."),
        work("meeting", "Réunion d'équipe", "Tu fais le point sur tes tâches.", "Role play: you chair a weekly team meeting. Ask the learner for a status update, about obstacles and next steps, and ask for their view on a decision."),
        work("report", "Rapport d'activité", "Tu présentes ton bilan du mois.", "Role play: you are the director. The learner, an IT and facilities supervisor, presents their monthly activity report. Ask about figures, problems and priorities."),
        work("supplier", "Négocier avec un fournisseur", "Tu commandes du matériel.", "Role play: you are a sales representative for an IT equipment supplier. The learner wants laptops. Discuss price, delivery time, warranty. Be a little firm so that they negotiate."),
        work("intervention", "Expliquer une intervention", "Tu rends compte à un collègue.", "Role play: you are a colleague taking over the shift. The learner explains a technical intervention they have just finished. Ask what was replaced, tested, and what remains to be done."),
        work("project", "Présenter un projet", "Tu présentes un projet informatique.", "Role play: you sit on the steering committee. The learner presents an IT project. Ask about objectives, budget, risks and timeline."),
        work("security", "Cybersécurité", "Tu sensibilises un collègue.", "Role play: you are an office colleague who has just received a suspicious email and may have clicked on the link. The learner works in IT. Ask what you should do and why."),
        work("newuser", "Arrivée d'un employé", "Tu prépares un poste et des accès.", "Role play: you are a new employee on your first day. The learner gives you your equipment and explains accounts, passwords and rules. Ask practical questions."),
        work("facilities", "Services généraux", "Tu gères une demande de maintenance.", "Role play: you are an office manager reporting facilities problems such as air conditioning, lighting and room bookings. The learner works in general services. Ask when it will be fixed."),
        work("interview", "Entretien d'embauche", "Tu es candidat.", "Role play: you interview the learner for an IT support supervisor position. Ask about experience, a difficult situation they handled, strengths and motivation."),
        work("phone", "Conversation téléphonique", "Tu appelles une entreprise.", "Role play: you are a receptionist on the phone. The learner asks to speak to someone who is not available. Offer to take a message and check spelling and phone number."),
        work("supervisor", "Recadrer avec tact", "Tu es superviseur.", "Role play: you are a team member who has missed two deadlines. The learner is your supervisor and must discuss it politely and agree a plan."),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}
