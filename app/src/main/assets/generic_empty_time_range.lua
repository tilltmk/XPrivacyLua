-- This file is part of XPrivacyLua.

-- XPrivacyLua is free software: you can redistribute it and/or modify
-- it under the terms of the GNU General Public License as published by
-- the Free Software Foundation, either version 3 of the License, or
-- (at your option) any later version.

-- XPrivacyLua is distributed in the hope that it will be useful,
-- but WITHOUT ANY WARRANTY; without even the implied warranty of
-- MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
-- GNU General Public License for more details.

-- You should have received a copy of the GNU General Public License
-- along with XPrivacyLua.  If not, see <http://www.gnu.org/licenses/>.

-- Copyright 2026 tilltmk

-- Zeitraum der Abfrage auf Länge null setzen, statt das Ergebnis durch nil zu ersetzen: die Methode liefert dann ihr
-- eigenes leeres Ergebnis. queryEvents/querySummary/queryDetails geben real nie null zurück, Apps prüfen nicht darauf.
-- Anfang und Ende sind immer die letzten beiden Argumente: (long, long) oder (int, String, long, long).
function before(hook, param)
    local b, e = 0, 1
    if pcall(function() return param:getArgument(3) end) then
        b, e = 2, 3
    end
    -- Ende auf den Anfang setzen, nicht umgekehrt: als Ende ist Long.MAX_VALUE üblich, das übersteht den Weg über Luas double nicht.
    -- tostring statt string.format('%d'): LuaJ schneidet bei %d auf 32 Bit ab; XParam wandelt die Zeichenkette in long.
    param:setArgument(e, tostring(param:getArgument(b)))
    return true
end
