package com.lifora.app.domain

import com.lifora.app.model.*

/**
 * Sample data for "Try with sample data", ported from src/lib/sample.ts: one believable person's life, filled in enough
 * that every page has something real to show (history for charts, streaks, balances...). Dates are relative to today.
 */
object Sample {
    /** Small repeatable "random" number in [0, 1) so the sample looks the same every time. */
    private fun rnd(i: Int): Double = ((((i.toLong() * 9301 + 49297) % 233280) + 233280) % 233280) / 233280.0

    private fun weekday(d: String): Int = Dates.weekday(d)
    private fun monday(d: String): String = Dates.addDays(d, -((weekday(d) + 6) % 7))
    private fun at(d: String, hhmm: String) = "${d}T$hhmm:00.000Z"
    private fun uid() = Engine.uid()

    /** Daily (or weekday-only) completions for the last `days` days, newest first, with a few skipped. */
    private fun dailyHistory(t: String, days: Int, seed: Int, weekdays: List<Int>? = null, est: Int? = null, spread: Double? = null, skipEvery: Int? = null): List<Completion> {
        val out = ArrayList<Completion>()
        for (k in 1..days) {
            val d = Dates.addDays(t, -k)
            if (weekdays != null && weekday(d) !in weekdays) continue
            val r = rnd(seed + k)
            if (skipEvery != null && skipEvery != 0 && r < 1.0 / skipEvery) { out.add(Completion(id = uid(), dueDate = d, doneDate = d, skipped = true)); continue }
            var c = Completion(id = uid(), dueDate = d, doneDate = d)
            if (est != null && est != 0) c = c.copy(estimateMin = est, actualMin = (JsCompat.round(est * (1 + (r - 0.35) * (spread ?: 0.4)) / 5) * 5).toInt())
            out.add(c)
        }
        return out
    }

    /** Habit log for the last `days` days: done on most planned days, a streak running up to yesterday. */
    private fun habitLog(t: String, days: Int, hDays: List<Int>?, target: Int, seed: Int, rate: Double, streak: Int): Map<String, Int> {
        val log = LinkedHashMap<String, Int>()
        for (k in 1..days) {
            val d = Dates.addDays(t, -k)
            if (!hDays.isNullOrEmpty() && weekday(d) !in hDays) continue
            val done = k <= streak || rnd(seed + k) < rate
            if (done) log[d] = target
            else if (target > 1) log[d] = Math.floor(target * rnd(seed + k * 3) * 0.7).toInt()
        }
        return log
    }

    private fun task(
        title: String, id: String = uid(), priority: String = "medium", status: String = "active", reminders: List<Int> = listOf(0), history: List<Completion> = emptyList(),
        createdAt: String, areaId: String? = null, categoryId: String? = null, dueDate: String? = null, dueTime: String? = null, durationMin: Int? = null,
        deadline: String? = null, amount: Double? = null, autopay: Boolean? = null, recurrence: Recurrence? = null, tags: List<String>? = null, notes: String? = null,
        assetId: String? = null, goalId: String? = null, waiting: Waiting? = null, blockedBy: List<String>? = null, steps: List<TaskStep>? = null,
        doneWithSteps: Boolean? = null, pushes: List<Push>? = null, inbox: Boolean? = null, someday: Boolean? = null,
        planId: String? = null, planOrder: Int? = null, planRepeat: String? = null,
    ) = Task(
        id = id, title = title, notes = notes, categoryId = categoryId, priority = priority, status = status, dueDate = dueDate, dueTime = dueTime, recurrence = recurrence,
        assetId = assetId, reminders = reminders, history = history, createdAt = createdAt, durationMin = durationMin, deadline = deadline, planId = planId,
        planRepeat = planRepeat, planOrder = planOrder, tags = tags, goalId = goalId, amount = amount, autopay = autopay, steps = steps, doneWithSteps = doneWithSteps,
        inbox = inbox, waiting = waiting, pushes = pushes, blockedBy = blockedBy, areaId = areaId, someday = someday,
    )

    fun sampleState(): State {
        val t = Dates.today()
        fun addDays(d: String, n: Int) = Dates.addDays(d, n)
        fun addMonths(d: String, n: Int) = Dates.addMonths(d, n)
        var s = StateRules.emptyState()
        s = s.copy(settings = s.settings.copy(onboarded = true, briefMorning = "07:00", briefEvening = "21:00", workStart = "09:00", workEnd = "18:00", workDays = listOf(1, 2, 3, 4, 5, 6)))
        val old = addDays(t, -90)

        /* ---------- Things you own ---------- */
        val bike = uid(); val ro = uid(); val ac = uid(); val car = uid()
        val assets = listOf(
            Asset(id = bike, name = "Splendor bike", type = "vehicle", categoryId = "vehicle", make = "Hero", model = "Splendor Plus",
                identifier = "TN 38 AB 1234", purchaseDate = addMonths(t, -30), purchasePrice = 82000.0, meterUnit = "km", createdAt = old,
                readings = listOf(Reading(uid(), addDays(t, -70), 12000.0), Reading(uid(), addDays(t, -30), 13800.0), Reading(uid(), addDays(t, -2), 14820.0))),
            Asset(id = car, name = "Swift car", type = "vehicle", categoryId = "vehicle", make = "Maruti Suzuki", model = "Swift VXi",
                identifier = "TN 38 CK 5521", purchaseDate = addMonths(t, -40), purchasePrice = 640000.0, meterUnit = "km", createdAt = old,
                readings = listOf(Reading(uid(), addDays(t, -120), 31200.0), Reading(uid(), addDays(t, -45), 35400.0), Reading(uid(), addDays(t, -5), 38900.0))),
            Asset(id = ro, name = "Kitchen RO purifier", type = "appliance", categoryId = "home", make = "Kent", purchaseDate = addMonths(t, -11), purchasePrice = 16500.0,
                warrantyUntil = addDays(t, 20), readings = emptyList(), createdAt = old),
            Asset(id = ac, name = "Bedroom AC", type = "appliance", categoryId = "home", make = "Daikin", model = "1.5 ton inverter", purchaseDate = addMonths(t, -20), purchasePrice = 42000.0,
                currentValue = 30000.0, valueAsOf = addMonths(t, -1), warrantyUntil = addMonths(t, 16), readings = emptyList(), createdAt = old),
        )
        val schedules = listOf(
            Schedule(id = uid(), assetId = bike, title = "Engine oil change", meterEvery = 3000.0, timeEvery = 6, timeUnit = "month", baselineDate = addDays(t, -70), baselineReading = 12000.0, reminderDays = 7, reminderUnits = 300.0,
                records = listOf(ServiceRecord(uid(), addDays(t, -70), reading = 12000.0, cost = 650.0, provider = "Sri Murugan Motors"), ServiceRecord(uid(), addDays(t, -250), reading = 9000.0, cost = 600.0, provider = "Sri Murugan Motors"))),
            Schedule(id = uid(), assetId = bike, title = "Chain clean and lube", meterEvery = 600.0, baselineDate = addDays(t, -30), baselineReading = 13800.0, reminderDays = 7, reminderUnits = 100.0, records = emptyList()),
            Schedule(id = uid(), assetId = car, title = "Periodic service (oil + filter)", meterEvery = 10000.0, timeEvery = 12, timeUnit = "month", baselineDate = addMonths(t, -10), baselineReading = 30000.0, reminderDays = 14, reminderUnits = 1000.0,
                records = listOf(ServiceRecord(uid(), addMonths(t, -10), reading = 30000.0, cost = 6400.0, provider = "Maruti service, Gandhipuram"))),
            Schedule(id = uid(), assetId = car, title = "Wheel alignment", meterEvery = 5000.0, timeEvery = 6, timeUnit = "month", baselineDate = addDays(t, -45), baselineReading = 35400.0, reminderDays = 7, records = listOf(ServiceRecord(uid(), addDays(t, -45), reading = 35400.0, cost = 500.0))),
            Schedule(id = uid(), assetId = ro, title = "Filter change", timeEvery = 6, timeUnit = "month", baselineDate = addMonths(addDays(t, 4), -6), reminderDays = 7, records = emptyList()),
            Schedule(id = uid(), assetId = ac, title = "Filter clean", timeEvery = 1, timeUnit = "month", baselineDate = addDays(t, -28), reminderDays = 3, records = listOf(ServiceRecord(uid(), addDays(t, -28)))),
            Schedule(id = uid(), assetId = ac, title = "AC service", timeEvery = 6, timeUnit = "month", baselineDate = addMonths(t, -4), reminderDays = 7, records = listOf(ServiceRecord(uid(), addMonths(t, -4), cost = 899.0, provider = "Cool Care"))),
        )

        /* ---------- Goals (made first so tasks and habits can point at them) ---------- */
        val japanSave = uid(); val japan = uid(); val fit = uid(); val project = uid(); val learn = uid()

        /* ---------- Tasks ---------- */
        val tilesId = uid(); val licenceId = uid(); val drawingsId = uid()
        val wd = listOf(1, 2, 3, 4, 5)
        val c20 = addDays(t, -20)
        fun tk(title: String, id: String = uid(), priority: String = "medium", status: String = "active", reminders: List<Int> = listOf(0), history: List<Completion> = emptyList(),
               createdAt: String = c20, areaId: String? = null, categoryId: String? = null, dueDate: String? = null, dueTime: String? = null, durationMin: Int? = null,
               deadline: String? = null, amount: Double? = null, autopay: Boolean? = null, recurrence: Recurrence? = null, tags: List<String>? = null, notes: String? = null,
               assetId: String? = null, goalId: String? = null, waiting: Waiting? = null, blockedBy: List<String>? = null, steps: List<TaskStep>? = null,
               doneWithSteps: Boolean? = null, pushes: List<Push>? = null, inbox: Boolean? = null, someday: Boolean? = null,
               planId: String? = null, planOrder: Int? = null, planRepeat: String? = null) =
            task(title, id, priority, status, reminders, history, createdAt, areaId, categoryId, dueDate, dueTime, durationMin, deadline, amount, autopay, recurrence, tags, notes,
                assetId, goalId, waiting, blockedBy, steps, doneWithSteps, pushes, inbox, someday, planId, planOrder, planRepeat)
        fun rec(every: Int, unit: String, anchor: String = "schedule", weekdays: List<Int>? = null) = Recurrence(every = every, unit = unit, anchor = anchor, weekdays = weekdays)
        fun done(due: String, doneDate: String = due, cost: Double? = null, est: Int? = null, actual: Int? = null) = Completion(uid(), due, doneDate, cost = cost, estimateMin = est, actualMin = actual)
        val nextSun = addDays(t, (7 - weekday(t)) % 7)
        var tasks = listOf(
            // bills (show up on Money > Bills too)
            tk("Pay electricity bill", areaId = "money", categoryId = "bills", priority = "high", dueDate = addDays(t, -1), amount = 1840.0, recurrence = rec(2, "month"), reminders = listOf(3, 0), createdAt = old,
                history = listOf(done(addMonths(addDays(t, -1), -2), addMonths(addDays(t, 1), -2), cost = 1760.0), done(addMonths(addDays(t, -1), -4), cost = 1920.0))),
            tk("Home internet bill", areaId = "money", categoryId = "bills", dueDate = addDays(t, 9), amount = 799.0, autopay = true, recurrence = rec(1, "month"), createdAt = old,
                history = listOf(1, 2, 3).map { k -> done(addMonths(addDays(t, 9), -k), cost = 799.0) }),
            tk("Pay property tax", areaId = "money", categoryId = "bills", priority = "high", dueDate = addDays(t, 4), deadline = addDays(t, 6), amount = 3450.0, reminders = listOf(7, 1, 0), tags = listOf("house")),
            tk("Renew vehicle insurance", areaId = "money", categoryId = "insurance", priority = "urgent", dueDate = addDays(t, 12), assetId = bike, recurrence = rec(1, "year"), reminders = listOf(30, 7, 1)),

            // home
            tk("Water the plants", areaId = "home", categoryId = "home", priority = "low", dueDate = t, recurrence = rec(3, "day", "completion"), createdAt = old,
                history = listOf(3, 6, 9, 13, 16, 19, 22, 26).map { k -> done(addDays(t, -k)) }),
            tk("Call plumber about kitchen tap", areaId = "home", categoryId = "home", dueDate = addDays(t, 2), waiting = Waiting("Plumber", addDays(t, -2), addDays(t, 1))),
            tk("Buy tiles for bathroom", id = tilesId, areaId = "home", categoryId = "shopping", dueDate = addDays(t, 3), tags = listOf("house"), notes = "Anti-skid, 1 x 1 ft, about 60 pieces."),
            tk("Tile the bathroom floor", areaId = "home", categoryId = "home", priority = "medium", dueDate = addDays(t, 8), blockedBy = listOf(tilesId), durationMin = 240, tags = listOf("house")),
            tk("Sort old house documents", areaId = "home", priority = "low", createdAt = addDays(t, -48)),

            // a few timed blocks so the calendar has a realistic week
            tk("Morning walk", areaId = "health", categoryId = "health", priority = "low", dueDate = t, dueTime = "06:30", durationMin = 45, goalId = fit, recurrence = rec(1, "day"), createdAt = old,
                history = dailyHistory(t, 28, seed = 11, est = 45, spread = 0.3, skipEvery = 7)),
            tk("Gym", areaId = "health", categoryId = "health", dueDate = addDays(t, 1), dueTime = "18:30", durationMin = 60, goalId = fit, recurrence = rec(2, "day"), createdAt = old,
                history = listOf(1, 3, 5, 7, 9, 13, 15, 17, 19, 21).mapIndexed { i, k -> done(addDays(t, -k), est = 60, actual = 70 + (i % 3) * 5) }),
            tk("Doctor appointment", areaId = "health", categoryId = "health", priority = "high", dueDate = addDays(t, 3), dueTime = "16:30", durationMin = 45, reminders = listOf(1, 0), notes = "Take last blood test report."),
            tk("Team stand-up", areaId = "career", dueDate = t, dueTime = "09:30", durationMin = 30, recurrence = rec(1, "day", weekdays = wd), createdAt = old,
                history = dailyHistory(t, 28, seed = 31, weekdays = wd, est = 30, spread = 0.5)),
            tk("Site visit: Ramesh house", areaId = "career", priority = "high", dueDate = t, dueTime = "10:30", durationMin = 120, goalId = project, tags = listOf("site"),
                steps = listOf(TaskStep(uid(), "Check column shuttering", true), TaskStep(uid(), "Measure slab level", false), TaskStep(uid(), "Photos for the owner", false))),
            tk("Review site estimates", areaId = "career", dueDate = t, dueTime = "15:00", durationMin = 90, tags = listOf("site"),
                pushes = listOf(Push(addDays(t, -4), addDays(t, -3), at(addDays(t, -4), "09:00"), "edit"), Push(addDays(t, -3), addDays(t, -1), at(addDays(t, -3), "09:00"), "snooze"), Push(addDays(t, -1), t, at(addDays(t, -1), "09:00"), "drag"))),
            tk("Supplier call: cement order", areaId = "career", categoryId = "bills", dueDate = addDays(t, 1), dueTime = "11:00", durationMin = 45, tags = listOf("site"), waiting = Waiting("Ultratech dealer", addDays(t, -3), addDays(t, 1))),
            tk("Finish structural drawings", id = drawingsId, areaId = "career", priority = "urgent", dueDate = addDays(t, 2), deadline = "${addDays(t, 4)}T17:00", durationMin = 180, goalId = project, tags = listOf("site")),
            tk("Send drawings to the owner", areaId = "career", priority = "high", dueDate = addDays(t, 4), blockedBy = listOf(drawingsId), goalId = project, tags = listOf("site")),
            tk("Plan next week", areaId = "growth", dueDate = nextSun, dueTime = "20:00", durationMin = 30, recurrence = rec(1, "week"), createdAt = old,
                history = listOf(1, 2, 3).map { k -> val d = addDays(nextSun, -7 * k); done(d, est = 30, actual = 25) }),
            tk("Renew trade licence", id = licenceId, areaId = "career", categoryId = "bills", priority = "high", dueDate = addDays(t, 10),
                steps = listOf(TaskStep(uid(), "Collect old licence papers", true), TaskStep(uid(), "Fill in the renewal form", false), TaskStep(uid(), "Pay the fee", false)), doneWithSteps = true),

            // with somebody, whom Social Link knows too
            tk("Buy a gift for Priya", categoryId = "shopping", dueDate = addDays(t, 1)).copy(people = listOf(SampleLink.PRIYA)),
            tk("Give Ravi his drill back", areaId = "home", priority = "low", dueDate = addDays(t, 3)).copy(people = listOf(SampleLink.RAVI)),

            // family, education, travel
            tk("Kids tuition pickup", areaId = "education", categoryId = "education", dueDate = t, dueTime = "17:30", durationMin = 30, recurrence = rec(1, "day", weekdays = wd), createdAt = old,
                history = dailyHistory(t, 21, seed = 51, weekdays = wd)),
            tk("Lunch with family", categoryId = "food", priority = "low", dueDate = addDays(t, 2), dueTime = "13:00", durationMin = 60, tags = listOf("family")),
            tk("Pay school term fees", areaId = "education", categoryId = "education", priority = "high", dueDate = addDays(t, 6), amount = 18500.0, reminders = listOf(7, 2, 0), tags = listOf("family")),
            tk("Apply for passport renewal", areaId = "travel", priority = "medium", dueDate = addDays(t, 20), reminders = listOf(3, 0), goalId = japan,
                steps = listOf(TaskStep(uid(), "Book a slot on the Passport Seva site", false), TaskStep(uid(), "Keep address proof ready", false))),
            tk("Book Japan flight tickets", areaId = "travel", priority = "low", dueDate = addMonths(t, 3), goalId = japan),

            // inbox and someday ideas
            tk("Look up a tile shop with a showroom", areaId = "home", priority = "low", inbox = true, createdAt = addDays(t, -1)),
            tk("Ask Kumar about the scaffolding rental", priority = "low", inbox = true, createdAt = t).copy(people = listOf(SampleLink.KUMAR)),
            tk("Learn basic Japanese", areaId = "growth", priority = "low", someday = true, goalId = japan),
            tk("Start a terrace vegetable garden", areaId = "hobbies", priority = "low", someday = true),

            // done recently, so Insights has a week to show
            tk("Book train tickets to Madurai", areaId = "travel", status = "done", dueDate = addDays(t, -3), history = listOf(done(addDays(t, -3), est = 20, actual = 15))),
            tk("Collect soil test report", areaId = "career", status = "done", dueDate = addDays(t, -6), tags = listOf("site"), goalId = project, history = listOf(done(addDays(t, -6), addDays(t, -5)))),
            tk("Fix the gate hinge", areaId = "home", status = "done", dueDate = addDays(t, -9), history = listOf(done(addDays(t, -9), cost = 350.0, est = 30, actual = 60))),
            tk("Finish online AutoCAD module 3", areaId = "growth", status = "done", dueDate = addDays(t, -4), goalId = learn, history = listOf(done(addDays(t, -4), est = 90, actual = 120))),
        )

        /* ---------- An imported plan (Plans page) ---------- */
        val planId = uid()
        val planStart = addDays(t, -7)
        val plan = Plan(id = planId, name = "Ramesh house: slab week", startDate = planStart, loop = false, cycleDays = 21, repeatsOn = true, paused = false, createdAt = planStart, areaId = "career")
        val rows = listOf(
            Triple(-7, "Mark the column positions", "08:00") to 120, Triple(-5, "Column steel check", "08:00") to 90, Triple(-2, "Pour columns", "07:30") to 240,
            Triple(2, "Slab shuttering check", "08:00") to 120, Triple(5, "Pour the roof slab", "06:30") to 360, Triple(6, "Start curing (water twice a day)", "07:00") to 30,
        )
        tasks = tasks + rows.mapIndexed { i, (r, mins) ->
            val (d, title, time) = r
            val date = addDays(t, d)
            val isDone = date < t
            tk(title, areaId = "career", dueDate = date, dueTime = time, durationMin = mins, planId = planId, planOrder = i, planRepeat = "none", goalId = project, tags = listOf("site"),
                status = if (isDone) "done" else "active", history = if (isDone) listOf(done(date)) else emptyList(), createdAt = planStart)
        }
        // sample tasks are never sent to Google Calendar
        tasks = tasks.map { it.copy(sample = true) }

        /* ---------- Your own task template ---------- */
        val templates = listOf(TaskTemplate(id = uid(), name = "Site visit", title = "Site visit: ", steps = listOf("Check drawings before leaving", "Measure and take photos", "Note material needed", "Update the owner"),
            areaId = "career", tags = listOf("site"), durationMin = 120, priority = "high", createdAt = old))

        /* ---------- Habits (Track page) ---------- */
        val habitStart = addDays(t, -131)
        val habitDefs = listOf(
            Habit(id = uid(), name = "Drink 8 glasses of water", color = "#4f8cff", target = 8, areaId = "health", createdAt = habitStart),
            Habit(id = uid(), name = "Read 20 minutes", color = "#a78bfa", target = 1, time = "21:30", durationMin = 20, areaId = "growth", goalId = learn, createdAt = habitStart),
            Habit(id = uid(), name = "Meditate", color = "#22c3a6", target = 1, days = wd, time = "06:00", durationMin = 15, areaId = "health", goalId = fit, cue = "After waking up", createdAt = habitStart),
            Habit(id = uid(), name = "No sugar", color = "#f2b134", target = 1, areaId = "health", createdAt = addDays(t, -40)),
        )
        val shape = listOf(0.75 to 9, 0.65 to 4, 0.85 to 12, 0.55 to 2)
        val habits = habitDefs.mapIndexed { i, h -> h.copy(log = habitLog(t, if (i == 3) 40 else 130, h.days, h.target, 100 * (i + 1), shape[i].first, shape[i].second)) }

        /* ---------- Focus sessions ---------- */
        data class F(val d: Int, val title: String, val minutes: Int, val time: String, val completed: Boolean)
        val focus = listOf(
            F(0, "Finish structural drawings", 50, "05:00", true), F(-1, "Finish structural drawings", 50, "04:30", true), F(-1, "Review site estimates", 25, "09:30", false),
            F(-2, "AutoCAD practice", 50, "13:30", true), F(-3, "Site report", 25, "05:00", true), F(-4, "Finish online AutoCAD module 3", 50, "14:00", true),
            F(-5, "Bills and paperwork", 25, "12:30", true), F(-6, "Site report", 50, "05:00", true), F(-8, "AutoCAD practice", 50, "13:30", true),
            F(-9, "Plan the slab week", 25, "04:30", true), F(-11, "Reading", 25, "16:00", true), F(-12, "Site report", 50, "05:00", true),
        )
        fun area(title: String) = if ("AutoCAD" in title || "Reading" in title) "growth" else if ("Bills" in title) "money" else "career"
        val focusSessions = focus.map { f ->
            val tkk = tasks.firstOrNull { it.title == f.title }
            FocusSession(id = uid(), title = f.title, start = at(addDays(t, f.d), f.time), minutes = if (f.completed) f.minutes else JsCompat.round(f.minutes * 0.6).toInt(),
                completed = f.completed, areaId = area(f.title), taskId = tkk?.id)
        }

        /* ---------- Weekly review notes ---------- */
        val reviews = listOf(
            WeekReview(addDays(monday(t), -7), "Columns poured on time. Kept pushing the estimates review, do it first thing Monday. Walked 6 of 7 days."),
            WeekReview(addDays(monday(t), -14), "Too many site calls. Try batching supplier calls after 11."),
        )

        /* ---------- Subscriptions ---------- */
        fun pay(date: String, amount: Double) = Payment(uid(), date, amount)
        val emi = uid(); val help = uid(); val van = uid(); val water = uid()
        fun repeating(id: String, name: String, amount: Double, cat: String, next: String, auto: Boolean) =
            Subscription(id = id, name = name, amount = amount, nextRenewal = next, status = "active", kind = "expense", categoryId = cat, autopay = auto, reminders = listOf(0), createdAt = old)
        val subscriptions = listOf(
            Subscription(id = uid(), name = "Mobile postpaid", amount = 399.0, cycleEvery = 1, cycleUnit = "month", nextRenewal = addDays(t, 5), status = "active", categoryId = "bills", autopay = true, reminders = listOf(3, 1),
                payments = listOf(1, 2, 3).map { k -> pay(addMonths(addDays(t, 5), -k), 399.0) }, createdAt = old),
            Subscription(id = uid(), name = "Music streaming", amount = 119.0, cycleEvery = 1, cycleUnit = "month", nextRenewal = addDays(t, 2), trialEnds = addDays(t, 2), status = "trial", categoryId = "entertainment", reminders = listOf(3, 1), payments = emptyList(), createdAt = addDays(t, -28)),
            Subscription(id = uid(), name = "Video streaming", amount = 1499.0, cycleEvery = 1, cycleUnit = "year", nextRenewal = addMonths(t, 7), status = "active", categoryId = "entertainment", reminders = listOf(7, 1), payments = listOf(pay(addMonths(t, -5), 1499.0)), createdAt = old),
            Subscription(id = uid(), name = "Cloud storage 100 GB", amount = 1300.0, cycleEvery = 1, cycleUnit = "year", nextRenewal = addMonths(t, 4), status = "active", categoryId = "other", reminders = listOf(7, 1), payments = emptyList(), createdAt = old),
            Subscription(id = uid(), name = "Gym membership", amount = 1200.0, cycleEvery = 1, cycleUnit = "month", nextRenewal = addDays(t, 14), status = "active", categoryId = "health", reminders = listOf(3), payments = listOf(1, 2).map { k -> pay(addMonths(addDays(t, 14), -k), 1200.0) }, createdAt = old),
            Subscription(id = uid(), name = "News app", amount = 99.0, cycleEvery = 1, cycleUnit = "month", nextRenewal = addDays(t, 20), status = "cancelled", cancelledAt = addDays(t, -10), categoryId = "entertainment", reminders = listOf(1), payments = emptyList(), createdAt = old),
            repeating(emi, "Personal loan EMI", 8500.0, "bills", addMonths(addDays(t, -3), 1), auto = true),
            repeating(help, "House help salary", 4000.0, "home", addMonths(addDays(t, -1), 1), auto = false),
            repeating(van, "School van", 2500.0, "education", addMonths(addDays(t, -4), 1), auto = true),
            repeating(water, "Drinking water cans", 80.0, "food", addDays(t, 2), auto = false).copy(cycleUnit = "week"),
        )

        /* ---------- Money in ---------- */
        val first = t.substring(0, 8) + "01"
        val fifth = t.substring(0, 8) + "05"
        val incomes = listOf(
            IncomeSource(id = uid(), name = "Salary", type = "salary", amount = 65000.0, every = 1, unit = "month", nextDate = addMonths(first, 1), anchorDay = 1, active = true, createdAt = old,
                receipts = (0..5).map { k -> pay(addMonths(first, -k), 65000.0) }),
            IncomeSource(id = uid(), name = "House rent received", type = "rent", amount = 9000.0, every = 1, unit = "month", nextDate = addMonths(fifth, if (fifth <= t) 1 else 0), anchorDay = 5, active = true, createdAt = old,
                receipts = (0..5).map { k -> pay(addMonths(fifth, -k), 9000.0) }.filter { it.date <= t }),
            IncomeSource(id = uid(), name = "Design consulting", type = "freelance", amount = 12000.0, active = true, createdAt = old, notes = "Paid per drawing set",
                receipts = listOf(pay(addDays(t, -18), 12000.0), pay(addDays(t, -52), 8000.0), pay(addDays(t, -95), 15000.0))),
        )
        val received = listOf(
            ReceivedMoney(uid(), addDays(t, -4), 1999.0, "refund", "Shoe shop", "Returned shoes", t),
            ReceivedMoney(uid(), addDays(t, -9), 3000.0, "onetime", "Appa", "For the bike service", t),
            ReceivedMoney(uid(), addDays(t, -12), 5000.0, "gift", "Uncle", "Birthday", t),
            ReceivedMoney(uid(), addDays(t, -16), 1450.0, "reimbursed", "Office", "Site travel", t),
            ReceivedMoney(uid(), addDays(t, -25), 250.0, "cashback", "UPI app", null, t),
        )

        /* ---------- Money out: six months of everyday spending ---------- */
        data class E(val d: Int, val amount: Int, val cat: String, val note: String)
        val exp = ArrayList<E>()
        for (m in 0 until 6) {
            val o = -30 * m
            exp.addAll(listOf(
                E(o - 3, 8500, "bills", "Personal loan EMI"), E(o - 1, 4000, "home", "House help salary"), E(o - 4, 2500, "education", "School van"), E(o - 5, 80, "food", "Drinking water cans"),
                E(o - 15, 2200, "food", "Groceries top-up"), E(o - 20, 1800, "food", "Family dinner"), E(o - 9, 900 + m * 50, "health", "Medicines"),
                E(o - 1, 2400 + m * 300, "food", "Monthly groceries"), E(o - 3, 640, "food", "Vegetables and milk"), E(o - 10, 580, "food", "Vegetables and milk"), E(o - 17, 720, "food", "Vegetables and milk"),
                E(o - 2, 850, "transport", "Petrol"), E(o - 12, 900, "transport", "Petrol"), E(o - 22, 800, "transport", "Petrol"),
                E(o - 6, 380, "food", "Dinner out"), E(o - 14, 520, "food", "Biryani order"),
            ))
        }
        exp.addAll(listOf(
            E(-5, 1999, "shopping", "Shoes"), E(-8, 450, "entertainment", "Movie"), E(-11, 1200, "health", "Medicines"), E(-19, 2600, "home", "Plumbing parts"),
            E(-40, 3200, "shopping", "Clothes"), E(-44, 650, "health", "Lab test"), E(-55, 4200, "home", "Paint for the gate"), E(-70, 2500, "education", "School books"), E(-78, 700, "entertainment", "Cricket match tickets"),
        ))
        val from = mapOf("Personal loan EMI" to emi, "House help salary" to help, "School van" to van, "Drinking water cans" to water)
        val manualExpenses = exp.filter { it.d <= 0 }.map { ManualExpense(uid(), addDays(t, it.d), it.amount.toDouble(), it.cat, it.note, repeatId = from[it.note]) }
        val budgets = listOf(
            Budget(id = uid(), name = "Monthly spending", amount = 45000.0, period = "month", createdAt = old),
            Budget(id = uid(), name = "Food & groceries", categoryId = "food", amount = 9000.0, period = "month", warnAt = 0.8, createdAt = old),
            Budget(id = uid(), name = "Fuel", categoryId = "transport", amount = 900.0, period = "week", createdAt = old),
            Budget(id = uid(), name = "Shopping this quarter", categoryId = "shopping", amount = 8000.0, period = "quarter", createdAt = old),
        )

        /* ---------- People who owe you, or you owe ---------- */
        val people = listOf(
            MoneyPerson(id = uid(), name = "Kumar", person = SampleLink.KUMAR.id, dueDate = addDays(t, 10), note = "For his shop deposit", createdAt = addDays(t, -60),
                entries = listOf(PersonEntry(uid(), addDays(t, -60), "lent", 10000.0), PersonEntry(uid(), addDays(t, -20), "repaid", 4000.0))),
            MoneyPerson(id = uid(), name = "Ravi", person = SampleLink.RAVI.id, note = "Paid my share at the hardware shop", createdAt = addDays(t, -7),
                entries = listOf(PersonEntry(uid(), addDays(t, -7), "borrowed", 2000.0))),
            MoneyPerson(id = uid(), name = "Selvi akka", person = SampleLink.SELVI.id, createdAt = addDays(t, -40),
                entries = listOf(PersonEntry(uid(), addDays(t, -40), "lent", 1500.0), PersonEntry(uid(), addDays(t, -15), "repaid", 1500.0))),
        )

        /* ---------- Shared and solo expense groups ---------- */
        val me = Ledger.ME
        val arun = uid(); val priya = uid(); val karthik = uid()
        val ooty = addDays(t, -24)
        val groups = listOf(
            ExpenseGroup(id = uid(), name = "Ooty trip", categoryId = "entertainment", countMyShare = true, createdAt = ooty,
                members = listOf(GroupMember(me, "You"), GroupMember(arun, "Arun", person = SampleLink.ARUN.id), GroupMember(priya, "Priya", person = SampleLink.PRIYA.id), GroupMember(karthik, "Karthik", person = SampleLink.KARTHIK.id)),
                expenses = listOf(
                    GroupExpense(uid(), ooty, "Hotel, 2 nights", 9600.0, me, "expense", listOf(me, arun, priya, karthik)),
                    GroupExpense(uid(), ooty, "Fuel and toll", 3200.0, arun, "expense", listOf(me, arun, priya, karthik), categoryId = "transport"),
                    GroupExpense(uid(), addDays(ooty, 1), "Dinner", 2400.0, priya, "expense", listOf(me, arun, priya, karthik), categoryId = "food"),
                    GroupExpense(uid(), addDays(ooty, 1), "Boat ride", 900.0, karthik, "expense", listOf(arun, priya, karthik)),
                    GroupExpense(uid(), addDays(ooty, 5), "Settled up", 2000.0, karthik, "settle", to = me),
                )),
            ExpenseGroup(id = uid(), name = "Bathroom repair", categoryId = "home", countMyShare = true, createdAt = addDays(t, -19),
                members = listOf(GroupMember(me, "You")),
                expenses = listOf(
                    GroupExpense(uid(), addDays(t, -19), "Pipes and fittings", 2600.0, me, "expense", listOf(me)),
                    GroupExpense(uid(), addDays(t, -6), "Plumber labour", 1500.0, me, "expense", listOf(me)),
                )),
        )

        /* ---------- Trading journal ---------- */
        val trades = listOf(
            Trade(uid(), "TCS", "stocks", "long", 10.0, 3420.0, addDays(t, -60), 3615.0, addDays(t, -21), 85.0, null, "Swing", null, addDays(t, -60)),
            Trade(uid(), "INFY", "stocks", "long", 15.0, 1580.0, addDays(t, -35), 1532.0, addDays(t, -12), 60.0, null, "Swing", "Exited on stop loss", addDays(t, -35)),
            Trade(uid(), "NIFTY FUT", "fno", "short", 25.0, 24350.0, addDays(t, -9), 24210.0, addDays(t, -8), 240.0, null, "Intraday", null, addDays(t, -9)),
            Trade(uid(), "HDFCBANK", "stocks", "long", 20.0, 1640.0, addDays(t, -14), null, null, 40.0, 1702.0, "Long term", null, addDays(t, -14)),
            Trade(uid(), "GOLDBEES", "mf", "long", 100.0, 62.4, addDays(t, -45), null, null, null, 66.1, "Long term", null, addDays(t, -45)),
        )

        /* ---------- Net worth ---------- */
        val bank = uid(); val cash = uid()
        val accounts0 = listOf(
            Account(bank, "Savings account", "bank", 185000.0, t, false, createdAt = old),
            Account(uid(), "Fixed deposit", "fd", 100000.0, addDays(t, -30), false, createdAt = old),
            Account(uid(), "Gold jewellery", "gold", 240000.0, addMonths(t, -2), false, createdAt = old),
            Account(cash, "Cash at home", "cash", 6000.0, t, false, createdAt = old),
            Account(uid(), "Personal loan", "loan", 60000.0, t, true, createdAt = old),
            Account(uid(), "Credit card", "card", 14500.0, t, true, createdAt = old),
        )
        // the last three weeks went through the bank account and the cash; the balances above already count them
        val recent = addDays(t, -21)
        val small = setOf("food", "transport")
        val linkedExpenses = manualExpenses.map { if (it.date >= recent) it.copy(accountId = if (it.categoryId in small) cash else bank) else it }
        val linkedIncomes = incomes.map { i -> i.copy(accountId = bank, receipts = i.receipts.map { r -> if (r.date >= recent) r.copy(accountId = bank) else r }) }
        val linkedReceived = received.map { if (it.date >= recent) it.copy(accountId = if (it.kind == "gift") cash else bank) else it }
        val transfers = listOf(Transfer(uid(), addDays(t, -10), 5000.0, bank, cash, "ATM", addDays(t, -10)))
        val linked = s.copy(manualExpenses = linkedExpenses, incomes = linkedIncomes, received = linkedReceived, transfers = transfers, accounts = accounts0)
        val accounts = accounts0.map { Accounts.withBalance(linked, it, it.balance, it.asOf) }
        // a few past months so the net worth chart has a history
        val netWorthSnaps = listOf(6, 5, 4, 3, 2, 1).mapIndexed { i, k ->
            val total = 1020000.0 + i * 26000 + (if (i == 3) -12000 else 0)
            val liabilities = 98000.0 - i * 6000
            NetWorthSnap(id = addMonths(t, -k).substring(0, 7), date = addMonths(t, -k), total = total, assets = total + liabilities, liabilities = liabilities, parts = emptyMap())
        }

        /* ---------- Renewals and documents ---------- */
        val renewals = listOf(
            Renewal(id = uid(), title = "Splendor bike insurance", kind = "insurance", assetId = bike, provider = "ICICI Lombard", expires = addDays(t, 18), cost = 1850.0, reminders = listOf(30, 7, 1), every = 1, unit = "year",
                history = listOf(RenewalRecord(uid(), addDays(addMonths(t, -12), 16), addDays(t, 18), 1720.0)), createdAt = old),
            Renewal(id = uid(), title = "Splendor bike PUC", kind = "puc", assetId = bike, expires = addDays(t, 75), reminders = listOf(30, 7, 1), every = 6, unit = "month", history = emptyList(), createdAt = old),
            Renewal(id = uid(), title = "Swift car insurance", kind = "insurance", assetId = car, provider = "HDFC Ergo", expires = addMonths(t, 5), cost = 14200.0, reminders = listOf(30, 7, 1), every = 1, unit = "year", history = emptyList(), createdAt = old),
            Renewal(id = uid(), title = "FASTag recharge", kind = "fastag", assetId = car, expires = addDays(t, 6), cost = 500.0, reminders = listOf(3, 1), history = emptyList(), createdAt = old),
            Renewal(id = uid(), title = "Family health insurance", kind = "health", provider = "Star Health", expires = addMonths(t, 2), cost = 21800.0, reminders = listOf(30, 7, 1), every = 1, unit = "year", history = emptyList(), createdAt = old),
            Renewal(id = uid(), title = "Passport", kind = "passport", number = "K1234567", expires = addMonths(t, 4), reminders = listOf(90, 30, 7), history = emptyList(), createdAt = old),
            Renewal(id = uid(), title = "Driving licence", kind = "licence", expires = addMonths(t, 26), reminders = listOf(60, 30), history = emptyList(), createdAt = old),
            Renewal(id = uid(), title = "RO yearly maintenance (AMC)", kind = "amc", assetId = ro, provider = "Kent", expires = addMonths(t, -1), cost = 2400.0, reminders = listOf(15, 3), every = 1, unit = "year", history = emptyList(), notRenewing = true, createdAt = old),
        )

        /* ---------- Savings and goals ---------- */
        val savingsGoals = listOf(
            SavingsGoal(id = japanSave, name = "Japan trip 2027", target = 300000.0, targetDate = addMonths(t, 10), color = "#8c9bff", createdAt = addMonths(t, -3),
                deposits = listOf(addMonths(t, -2), addMonths(t, -1), addDays(t, -3)).map { date -> pay(date, 25000.0) }),
            SavingsGoal(id = uid(), name = "Emergency fund", target = 200000.0, color = "#22c3a6", createdAt = old,
                deposits = listOf(addMonths(t, -3), addMonths(t, -2), addMonths(t, -1)).mapIndexed { i, date -> pay(date, 30000.0 + i * 5000) }),
            SavingsGoal(id = uid(), name = "New laptop", target = 80000.0, targetDate = addMonths(t, 4), color = "#f2b134", createdAt = addMonths(t, -2),
                deposits = listOf(pay(addMonths(t, -2), 15000.0), pay(addDays(t, -10), 10000.0), pay(addDays(t, -2), -5000.0))),
        )
        val goals = listOf(
            Goal(japan, "Japan 2027", "#8c9bff", addMonths(t, 10), japanSave, areaId = "travel", createdAt = addMonths(t, -3)),
            Goal(project, "Hand over Ramesh house", "#4f8cff", addMonths(t, 3), note = "Ground floor done, first floor slab next.", areaId = "career", createdAt = addMonths(t, -2)),
            Goal(fit, "Lose 5 kg", "#e377c2", addMonths(t, 4), areaId = "health", createdAt = addMonths(t, -2), numbers = listOf(
                GoalNumber(uid(), "Weight", "kg", 78.0, 73.0, mapOf(addDays(t, -40) to 77.4, addDays(t, -25) to 76.8, addDays(t, -11) to 76.1, addDays(t, -2) to 75.5)))),
            Goal(uid(), "Pay off the bike loan", "#f2b134", done = true, doneAt = addDays(t, -3), areaId = "money", createdAt = addMonths(t, -8)),
            Goal(learn, "Get better at AutoCAD", "#a78bfa", areaId = "growth", createdAt = addMonths(t, -2)),
        )
        val bucket = listOf(
            Wish(uid(), "See cherry blossom in Japan", goalId = japan, createdAt = addMonths(t, -3)),
            Wish(uid(), "Trek to Everest Base Camp", note = "Best in April or October.", cost = 150000.0, createdAt = addMonths(t, -6)),
            Wish(uid(), "Learn to swim", year = Dates.clock().year, cost = 4000.0, createdAt = addMonths(t, -5)),
            Wish(uid(), "Build a house of my own", createdAt = addMonths(t, -5)),
            Wish(uid(), "Ride to Ladakh", note = "With Karthik, nine days.", doneAt = addMonths(t, -4), createdAt = old),
        )
        fun top(name: String, size: Int, vararg items: String) = TopList(uid(), name, size, items.mapIndexed { i, x -> TopItem(uid(), x, i + 1) }, addMonths(t, -2))
        val topLists = listOf(
            top("Priorities this year", 3, "Health", "Family time", "Finish the Ramesh house"),
            top("Books", 5, "Ponniyin Selvan", "Atomic Habits", "Wings of Fire", "The Alchemist", "Deep Work"),
        )
        // as it will be read back: the warranties of its things are renewals too, and belong to the sample
        val all = StateRules.normalize(s.copy(
            assets = assets, schedules = schedules, tasks = tasks, plans = listOf(plan), templates = templates, habits = habits, focusSessions = focusSessions, reviews = reviews,
            subscriptions = subscriptions, incomes = linkedIncomes, received = linkedReceived, manualExpenses = linkedExpenses, transfers = transfers, budgets = budgets, people = people, groups = groups,
            trades = trades, accounts = accounts, netWorthSnaps = netWorthSnaps, renewals = renewals, savingsGoals = savingsGoals, goals = goals, bucket = bucket, topLists = topLists,
        ))
        val usual = ids(StateRules.emptyState()).toSet()
        return all.copy(settings = all.settings.copy(sampleIds = ids(all).filter { it !in usual }, sampleDay = t))
    }

    /** The ids of everything a person can add. */
    private fun ids(s: State): List<String> = s.tasks.map { it.id } + s.assets.map { it.id } + s.schedules.map { it.id } + s.subscriptions.map { it.id } + s.incomes.map { it.id } +
        s.manualExpenses.map { it.id } + s.received.map { it.id } + s.budgets.map { it.id } + s.plans.map { it.id } + s.habits.map { it.id } + s.focusSessions.map { it.id } +
        s.savingsGoals.map { it.id } + s.people.map { it.id } + s.groups.map { it.id } + s.trades.map { it.id } + s.reviews.map { it.id } + s.renewals.map { it.id } +
        s.accounts.map { it.id } + s.transfers.map { it.id } + s.netWorthSnaps.map { it.id } + s.goals.map { it.id } + s.bucket.map { it.id } + s.topLists.map { it.id } + s.templates.map { it.id }

    fun has(s: State): Boolean = !s.settings.sampleIds.isNullOrEmpty()

    /**
     * The data without the sample. What the person added stays, also when it named something of the sample (a task for the sample's bike): only that link goes.
     * A service schedule goes with its asset, as when the asset is deleted.
     */
    fun remove(s: State): State {
        val gone = s.settings.sampleIds.orEmpty().toSet()
        if (gone.isEmpty()) return s
        // samples of before 3.14.1 do not name the warranties of their things
        fun warranty(id: String) = id.startsWith("warranty-") && id.removePrefix("warranty-") in gone
        fun String?.left() = this?.takeIf { it !in gone }
        return s.copy(
            tasks = s.tasks.filter { it.id !in gone }.map { t ->
                t.copy(accountId = t.accountId.left(), assetId = t.assetId.left(), goalId = t.goalId.left(), planId = t.planId.left(), blockedBy = t.blockedBy?.filter { it !in gone }?.ifEmpty { null },
                    people = t.people?.filter { !SampleLink.owns(it.id) }?.ifEmpty { null })
            },
            assets = s.assets.filter { it.id !in gone }, schedules = s.schedules.filter { it.id !in gone && it.assetId !in gone },
            subscriptions = s.subscriptions.filter { it.id !in gone }.map { it.copy(accountId = it.accountId.left()) },
            incomes = s.incomes.filter { it.id !in gone }.map { i -> i.copy(accountId = i.accountId.left(), receipts = i.receipts.map { it.copy(accountId = it.accountId.left()) }) },
            manualExpenses = s.manualExpenses.filter { it.id !in gone }.map { it.copy(accountId = it.accountId.left()) },
            received = s.received.filter { it.id !in gone }.map { it.copy(accountId = it.accountId.left()) },
            budgets = s.budgets.filter { it.id !in gone }, plans = s.plans.filter { it.id !in gone },
            habits = s.habits.filter { it.id !in gone }.map { it.copy(goalId = it.goalId.left()) }, focusSessions = s.focusSessions.filter { it.id !in gone },
            savingsGoals = s.savingsGoals.filter { it.id !in gone }.map { it.copy(accountId = it.accountId.left()) },
            people = s.people.filter { it.id !in gone }.map { p -> p.copy(person = p.person?.takeIf { !SampleLink.owns(it) }) },
            groups = s.groups.filter { it.id !in gone }.map { g -> g.copy(members = g.members.map { m -> m.copy(person = m.person?.takeIf { !SampleLink.owns(it) }) }) }, trades = s.trades.filter { it.id !in gone },
            reviews = s.reviews.filter { it.id !in gone }, renewals = s.renewals.filter { it.id !in gone && !warranty(it.id) }.map { it.copy(assetId = it.assetId.left()) },
            accounts = s.accounts.filter { it.id !in gone }, transfers = s.transfers.filter { it.id !in gone }, netWorthSnaps = s.netWorthSnaps.filter { it.id !in gone },
            goals = s.goals.filter { it.id !in gone }.map { it.copy(savingsGoalId = it.savingsGoalId.left()) },
            bucket = s.bucket.filter { it.id !in gone }.map { it.copy(goalId = it.goalId.left()) }, topLists = s.topLists.filter { it.id !in gone }, templates = s.templates.filter { it.id !in gone },
            notifications = s.notifications.filter { it.ref.id !in gone },
            bin = Bin.without(s.bin, gone),
            settings = s.settings.copy(sampleIds = null, sampleDay = null),
            togetherAsks = s.togetherAsks.filter { it.pair != SampleLink.PAIR },
        )
    }
}
