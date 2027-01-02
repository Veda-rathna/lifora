package com.lifora.app.domain

import com.lifora.app.model.Account
import com.lifora.app.model.MoneyPerson
import com.lifora.app.model.PersonEntry
import com.lifora.app.model.SavingsGoal
import com.lifora.app.model.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Money entries as people say them, in the exact words a phone writes down. */
class MoneyTalkTest {
    @Before fun inMoney() { Edition.money = true }
    @After fun inLifora() { Edition.money = false }
    private val ref = "2026-12-23" // a Wednesday
    private val st = State(
        categories = StateRules.DEFAULT_CATEGORIES,
        accounts = listOf(Account("c", "Wallet cash", "cash", 1000.0, ref), Account("h", "HDFC Bank", "bank", 50000.0, ref), Account("s", "SBI savings", "bank", 9000.0, ref), Account("cc", "ICICI credit card", "card", 0.0, ref, liability = true)),
        people = listOf(MoneyPerson("k", "Kumar", entries = listOf(PersonEntry("1", ref, "lent", 5000.0))), MoneyPerson("r", "Ravi", entries = listOf(PersonEntry("2", ref, "borrowed", 2000.0)))),
        savingsGoals = listOf(SavingsGoal("j", "Japan trip 2027", 300000.0, color = "#fff"), SavingsGoal("e", "Emergency fund", 1000.0, color = "#fff")),
    )

    /** "kind amount title | category | from>to | date", leaving out what is empty */
    private fun show(h: Heard): String = when (h) {
        is Heard.Other -> "other:${h.parsed.kind}"
        is Heard.Money -> buildList {
            add("${h.kind} ${MoneyStyle.INR.plain(h.amount)} ${if (h.kind.owed) h.person + (if (h.what.isEmpty()) "" else " / ${h.what}") else if (h.kind == TalkKind.RECEIVED) MoneyTalk.title(h, st) else if (h.kind == TalkKind.SAVING) h.goalId ?: "?" else h.what}".trim())
            if (h.categoryId != null) add(h.categoryId!!)
            if (h.accountId != null) add(h.accountId!! + (h.toId?.let { ">$it" } ?: ""))
            if (h.date != ref) add(h.date.substring(5))
        }.joinToString(" | ")
    }
    private fun said(text: String, money: Boolean = true) = MoneyTalk.read(text, ref, st, money).joinToString(" ; ") { show(it) }
    private fun check(vararg p: Pair<String, String>) = assertEquals(p.joinToString("\n") { "${it.first} => ${it.second}" }, p.joinToString("\n") { "${it.first} => ${said(it.first)}" })

    @Test fun numbers() {
        val p = listOf(
            "petrol five hundred" to "petrol 500", "two thousand five hundred" to "2500", "one lakh twenty thousand" to "120000", "two fifty" to "250", "two fifty five" to "255",
            "one hundred and fifty" to "150", "twenty-five" to "25", "one and a half lakh" to "150000", "half a lakh" to "50000", "one point five lakh" to "150000", "2 thousand 500" to "2500",
            "1 lakh 20 thousand" to "120000", "5 hundred" to "500", "fifteen hundred" to "1500", "a thousand" to "1000", "one time" to "one time", "two tickets three hundred" to "two tickets 300",
            "five rupees" to "5 rupees", "two hundred and milk sixty" to "200 and milk 60", "five hundred, sixty" to "500, 60", "1.5 lakh" to "150000", "₹2 thousand" to "₹2000", "call at 5" to "call at 5",
            "ten thousand five hundred and fifty five" to "10555", "tea twenty milk thirty" to "tea 20 milk 30", "nine hundred ninety nine" to "999", "500 60" to "500 60", "5k" to "5k",
        )
        assertEquals(p.joinToString("\n") { "${it.first} => ${it.second}" }, p.joinToString("\n") { "${it.first} => ${Spoken.digits(it.first)}" })
    }

    @Test fun spending() = check(
        "petrol 500" to "EXPENSE 500 Petrol | transport | c",
        "patrol 500 rupees" to "EXPENSE 500 Petrol | transport | c",
        "I spent five hundred rupees on petrol" to "EXPENSE 500 Petrol | transport | c",
        "spent 250 for tea and snacks" to "EXPENSE 250 Tea and snacks | food | c",
        "Rs 1,250 groceries by card" to "EXPENSE 1,250 Groceries | food | cc",
        "paid 1200 electricity bill from HDFC" to "EXPENSE 1,200 Electricity bill | bills | h",
        "yesterday lunch 180 using G Pay" to "EXPENSE 180 Lunch | food | h | 12-22",
        "bought 2 shirts 1500" to "EXPENSE 1,500 2 shirts | shopping | c",
        "on Monday medicine 340" to "EXPENSE 340 Medicine | health | c | 12-21",
        "bus ticket 45 two days ago" to "EXPENSE 45 Bus ticket | transport | c | 12-21",
        "paid rent fifteen thousand on 5th" to "EXPENSE 15,000 Rent | home | c | 12-05",
        "salary paid to driver 5000" to "EXPENSE 5,000 Salary paid to driver | c",
        "bought gift 800" to "EXPENSE 800 Gift | c",
        "home loan EMI 22000 from SBI" to "EXPENSE 22,000 Home loan EMI | s",
        "paid 300 to Selvam for flowers" to "EXPENSE 300 Selvam for flowers | c",
        "coffee 20 rupees 50 paise" to "EXPENSE 20.5 Coffee | food | c",
        "petrol" to "EXPENSE 0 Petrol | transport | c",
        "500" to "EXPENSE 500 | c",
    )

    @Test fun harderSpending() = check(
        "add an expense of 350 for dinner at Saravana Bhavan" to "EXPENSE 350 Dinner at Saravana Bhavan | food | c",
        "yesterday I spent 1,200 on groceries from HDFC" to "EXPENSE 1,200 Groceries | food | h | 12-22",
        "Swiggy 456" to "EXPENSE 456 Swiggy | food | c",
        "mobile recharge 299 by PhonePe" to "EXPENSE 299 Mobile recharge | bills | h",
        "electricity bill 1200" to "EXPENSE 1,200 Electricity bill | bills | c",
        "school fees 25 thousand paid by SBI" to "EXPENSE 25,000 School fees | education | s",
        "cement 20 bags 8400" to "EXPENSE 8,400 Cement 20 bags | c",
        "paid the plumber 600 cash" to "EXPENSE 600 Plumber | c",
        "gave 200 to the driver" to "EXPENSE 200 Driver | c",
        "12 December train ticket 850" to "EXPENSE 850 Train ticket | transport | c | 12-12",
        "transferred 5000 to landlord from HDFC" to "EXPENSE 5,000 Transferred to landlord | h",
        "cash 50 for parking" to "EXPENSE 50 Parking | transport | c",
        "sent 500 to Amma" to "EXPENSE 500 Sent to Amma | c",
        "Petrol 500. Milk 60." to "EXPENSE 500 Petrol | transport | c ; EXPENSE 60 Milk | food | c",
        "land registration 5000" to "EXPENSE 5,000 Land registration | c",
    )

    @Test fun severalAtOnce() = check(
        "petrol 500 and milk 60" to "EXPENSE 500 Petrol | transport | c ; EXPENSE 60 Milk | food | c",
        "petrol 500 milk 60 auto 80" to "EXPENSE 500 Petrol | transport | c ; EXPENSE 60 Milk | food | c ; EXPENSE 80 Auto | transport | c",
        "spent 500 on petrol 60 on milk" to "EXPENSE 500 Petrol | transport | c ; EXPENSE 60 Milk | food | c",
        "tea and snacks 80 and petrol 200" to "EXPENSE 80 Tea and snacks | food | c ; EXPENSE 200 Petrol | transport | c",
        "500 for tea and snacks and 200 for auto" to "EXPENSE 500 Tea and snacks | food | c ; EXPENSE 200 Auto | transport | c",
        "yesterday petrol 500, vegetables 120, medicine 340" to "EXPENSE 500 Petrol | transport | c | 12-22 ; EXPENSE 120 Vegetables | food | c | 12-22 ; EXPENSE 340 Medicine | health | c | 12-22",
        "petrol 500 rupees milk 60 rupees" to "EXPENSE 500 Petrol | transport | c ; EXPENSE 60 Milk | food | c",
        "got salary 45000 and petrol 500" to "INCOME 45,000 Salary | h ; EXPENSE 500 Petrol | transport | c",
        "lent Kumar 500 and Ravi 300" to "LENT 500 Kumar ; LENT 300 Ravi",
    )

    @Test fun moneyIn() = check(
        "salary credited 45000" to "INCOME 45,000 Salary | h",
        "got 10000 from Infosys" to "INCOME 10,000 Infosys | h",
        "rent received 8000 in SBI" to "INCOME 8,000 Rent | s",
        "Appa sent me 5000" to "RECEIVED 5,000 From Appa | h",
        "got 2000 from Amma in cash" to "RECEIVED 2,000 From Amma | c",
        "refund 1999 from Amazon" to "RECEIVED 1,999 Refund from Amazon | h",
        "cash back 50 from Paytm" to "RECEIVED 50 Cashback | h",
        "Suresh gave me 700" to "RECEIVED 700 From Suresh | h",
    )

    @Test fun owed() = check(
        "lent Kumar two thousand" to "LENT 2,000 Kumar",
        "I lent 500 to Suresh for lunch" to "LENT 500 Suresh / Lunch",
        "land 500 to Suresh" to "LENT 500 Suresh",
        "gave Suresh 3000 loan" to "LENT 3,000 Suresh",
        "Suresh borrowed 700 from me" to "LENT 700 Suresh",
        "Suresh owes me 900" to "LENT 900 Suresh",
        "borrowed 1500 from Mani" to "BORROWED 1,500 Mani",
        "I owe Mani 400" to "BORROWED 400 Mani",
        "Mani lent me 800" to "BORROWED 800 Mani",
        "took 600 from Mani" to "BORROWED 600 Mani",
        "Kumar returned 1000" to "REPAID 1,000 Kumar",
        "Kumar paid me back 1000" to "REPAID 1,000 Kumar",
        "got back 500 from Kumaar" to "REPAID 500 Kumar",
        "Kumar gave me 1000" to "REPAID 1,000 Kumar",
        "paid back Ravi 700" to "PAID_BACK 700 Ravi",
        "returned 700 to Ravi" to "PAID_BACK 700 Ravi",
        "gave Ravi 700" to "PAID_BACK 700 Ravi",
        "gave Kumar 700" to "LENT 700 Kumar",
    )

    @Test fun betweenAccountsAndSavings() = check(
        "withdrew 5000 from HDFC" to "TRANSFER 5,000 ATM | h>c",
        "ATM two thousand" to "TRANSFER 2,000 ATM | h>c",
        "transferred 3000 from HDFC to SBI" to "TRANSFER 3,000 | h>s",
        "move 3000 to SBI from H D F C" to "TRANSFER 3,000 | h>s",
        "transferred 3000 to SBI" to "TRANSFER 3,000 | h>s",
        "deposited 4000 cash in SBI" to "TRANSFER 4,000 Cash deposit | c>s",
        "paid credit card bill 8000 from SBI" to "TRANSFER 8,000 Card bill | s>cc",
        "saved 5000 for Japan trip" to "SAVING 5,000 j",
        "add 2000 to emergency fund" to "SAVING 2,000 e",
        "saved 1000" to "SAVING 1,000 ?",
    )

    @Test fun plansStayPlans() {
        check("pay rent 15k on 5th every month" to "other:bill", "remind me to pay 500 tomorrow" to "other:expense")
        assertEquals("EXPENSE 500 Petrol | transport | c", said("petrol 500", money = false))
    }

    @Test fun inLiforaItIsNeverMoney() {
        Edition.money = false
        try { assertEquals(listOf("other:task", "other:habit", "other:task"), listOf("call Ravi", "gym 6am daily", "petrol 500").map { said(it, money = false) }) } finally { Edition.money = true }
    }

    @Test fun tamil() = check(
        "பெட்ரோல் 500 ரூபாய்" to "EXPENSE 500 Petrol | transport | c",
        "பெட்ரோலுக்கு ஐநூறு ரூபாய் செலவு" to "EXPENSE 500 Petrol | transport | c",
        "நேற்று காய்கறி 120 பால் 60" to "EXPENSE 120 Vegetables | food | c | 12-22 ; EXPENSE 60 Milk | food | c | 12-22",
        "சம்பளம் 45000 வந்தது" to "INCOME 45,000 Salary | h",
        "அம்மா 5000 அனுப்பினாங்க" to "RECEIVED 5,000 From Amma | h",
        "குமாருக்கு 2000 கடன் கொடுத்தேன்" to "LENT 2,000 Kumar",
        "செல்விக்கு 300 கடன் கொடுத்தேன்" to "LENT 300 செல்வி",
        "மீனாகிட்ட 300 கடன் வாங்கினேன்" to "BORROWED 300 மீனா",
        "மணிகிட்ட ஆயிரத்து ஐநூறு கடன் வாங்கினேன்" to "BORROWED 1,500 மணி",
        "வாடகை 15000 கட்டினேன்" to "EXPENSE 15,000 Rent | home | c",
        "இரண்டாயிரம் ஏடிஎம் எடுத்தேன்" to "TRANSFER 2,000 ATM | h>c",
        "petrol ku 500 selavu" to "EXPENSE 500 Petrol | transport | c",
    )

    @Test fun listensOnUntilTheEntryIsWhole() {
        fun done(t: String) = MoneyTalk.complete(t, ref, st, true)
        assertFalse(done("petrol")); assertFalse(done("500")); assertFalse(done("lent 500")); assertFalse(done("spent 500 on"))
        assertTrue(done("petrol 500")); assertTrue(done("lent Kumar 500")); assertTrue(done("withdrew 500"))
    }

    @Test fun picksTheGuessThatReadsBest() {
        fun best(vararg g: String) = MoneyTalk.best(g.toList(), "", ref, st, true)
        assertEquals("petrol 500", best("petal 500", "petrol 500"))
        assertEquals("groceries 1200", best("groceries", "groceries 1200"))
        assertEquals("petrol 500", best("petrol 500", "petrol 5000"))
        assertEquals("", best())
        assertEquals("milk 60", MoneyTalk.best(listOf("milk 60", "silk 60"), "petrol 500", ref, st, true))
    }

    @Test fun savesAndTakesBack() {
        for (t in listOf("petrol 500", "salary 45000", "Appa sent me 5000", "withdrew 500", "lent Kumar 500", "lent Suresh 500", "saved 500 for Japan trip")) {
            val h = MoneyTalk.read(t, ref, st).single() as Heard.Money
            assertEquals(t, null, MoneyTalk.missing(h, st))
            val after = MoneyTalk.add(st, h, "new", ref)
            assertTrue(t, after != st)
            assertEquals(t, st, MoneyTalk.remove(after, "new"))
        }
        val lent = MoneyTalk.add(st, MoneyTalk.read("lent Kumar 500", ref, st).single() as Heard.Money, "new", ref)
        assertEquals(5500.0, Ledger.personBalance(lent.people.first { it.name == "Kumar" }), 0.0)
    }
}
