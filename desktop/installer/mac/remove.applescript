-- "Remove Lifora", beside Lifora in the .dmg. It asks here; remove.sh, which lies inside it, does the work.
on run
	set work to quoted form of POSIX path of (path to resource "remove.sh")
	set place to do shell script "/bin/sh " & work & " find"
	if place is "" then
		display dialog "Lifora is not in the Applications folder of this Mac, so there is nothing to remove." with title "Remove Lifora" buttons {"OK"} default button "OK"
		return
	end if
	display dialog "Remove Lifora from this Mac?" & return & return & "It goes to the Bin. The next question is about your data." with title "Remove Lifora" buttons {"Cancel", "Remove"} default button "Remove" cancel button "Cancel"
	do shell script "/bin/sh " & work & " quit " & quoted form of place
	try
		do shell script "/bin/sh " & work & " bin " & quoted form of place
	on error
		-- not allowed to: Finder may, and asks for the password when it needs one
		set lifora to (POSIX file place) as alias
		tell application "Finder" to delete lifora
	end try
	if (do shell script "/bin/sh " & work & " left") is not "" then
		set answer to button returned of (display dialog "Lifora was removed. Keep your data on this Mac?" & return & return & "Your tasks, money and settings are still here, and Lifora finds them when you install it again. What is in your Google Drive stays there either way." with title "Remove Lifora" buttons {"Delete my data", "Keep my data"} default button "Keep my data")
		if answer is "Delete my data" then do shell script "/bin/sh " & work & " forget"
	else
		display dialog "Lifora was removed." with title "Remove Lifora" buttons {"OK"} default button "OK"
	end if
end run
