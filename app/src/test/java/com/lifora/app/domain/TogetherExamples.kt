package com.lifora.app.domain

/** The examples of the format, as they are in docs/together/examples of the repository of Social Link. In the code, because the tests on an iPhone have no files beside them. */
internal object TogetherExamples {
    const val SOCIAL_LINK = """{
 "format": "social-link-lifora",
 "version": 1,
 "app": "social-link",
 "pair": "p-7f3a",
 "state": "on",
 "basis": 41,
 "written": "2027-01-01T12:00:00Z",
 "people": [
  {
   "id": "c_arun",
   "name": "Arun Kumar",
   "birthday": "1991-02-10"
  },
  {
   "id": "c_meena",
   "name": "Meena Lakshmi",
   "nick": "Meenu",
   "birthday": "--01-02"
  }
 ],
 "joined": [
  {
   "from": "c_arun_old",
   "to": "c_arun"
  }
 ],
 "reminders": [
  {
   "id": "e_1",
   "title": "Ask about the lunch",
   "people": [
    "c_meena"
   ],
   "date": "2027-01-03",
   "time": "18:30",
   "done": false
  }
 ],
 "events": [
  {
   "id": "e_2",
   "title": "Dinner",
   "people": [
    "c_arun",
    "c_meena"
   ],
   "date": "2027-01-09",
   "time": "19:00",
   "place": "Besant Nagar"
  }
 ],
 "requests": [
  {
   "id": "r_1",
   "at": "2027-01-01T11:58:00Z",
   "do": "tick",
   "of": "t_drill",
   "date": "2027-01-02"
  },
  {
   "id": "r_2",
   "at": "2027-01-01T11:59:00Z",
   "do": "match",
   "of": "m_ravi",
   "person": "c_arun"
  }
 ],
 "answers": []
}"""

    const val LIFORA = """{
 "format": "social-link-lifora",
 "version": 1,
 "app": "lifora",
 "pair": "p-7f3a",
 "state": "on",
 "basis": 907,
 "written": "2027-01-01T12:00:00Z",
 "tasks": [
  {
   "id": "t_drill",
   "title": "Return the drill",
   "people": [
    "c_arun"
   ],
   "date": "2027-01-02",
   "done": false,
   "tick": true
  }
 ],
 "owed": [
  {
   "id": "m_arun",
   "name": "Arun Kumar",
   "person": "c_arun",
   "balance": "500",
   "currency": "INR",
   "due": "2027-01-10",
   "last": [
    {
     "date": "2026-12-28",
     "kind": "lent",
     "amount": "500",
     "note": "Cab"
    }
   ]
  }
 ],
 "names": [
  {
   "key": "m_ravi",
   "name": "Ravi",
   "from": "owed"
  }
 ],
 "requests": [],
 "answers": [
  {
   "id": "r_0",
   "ok": false,
   "why": "moved"
  }
 ]
}"""
}
