# Spec Delta

## ADDED Requirements

### Requirement: A search covers the saved subtitles of watched videos
A search of saved subtitles SHALL look only at the lines of videos whose subtitles are saved and that are marked watched now. A video SHALL join the search when it is marked watched and leave it when it is marked unwatched, while its subtitles stay saved.

#### Scenario: Downloaded but not watched
- **WHEN** an overnight download saved a video's subtitles, the user hasn't watched it, and the user searches for a word in one of its lines
- **THEN** the search doesn't find that line

#### Scenario: Marked watched later
- **WHEN** the user marks that video watched and searches for the same word
- **THEN** the search finds the line

#### Scenario: Marked unwatched
- **WHEN** the user marks a watched video unwatched and searches for a word in one of its lines
- **THEN** the search doesn't find that line, and the video's subtitles stay saved

### Requirement: A search finds the lines that hold every word of the query
A search SHALL find each saved line that holds every word of the query, in any order. The words SHALL match within one line, never across two lines. Case SHALL NOT matter for the capital and small letters that Unicode 6.1 paired, and neither SHALL a single accent on a Latin letter.

#### Scenario: Two words in any order
- **WHEN** a saved line reads "Hold the straightedge against the light" and the user searches for "light straightedge"
- **THEN** the search finds that line

#### Scenario: One word is missing
- **WHEN** a saved line reads "Hold the straightedge against the light" and the user searches for "light lamp"
- **THEN** the search doesn't find that line

#### Scenario: Words on two lines
- **WHEN** one saved line ends with "reading" and the next starts with "light", and the user searches for "reading light"
- **THEN** the search finds neither line

#### Scenario: Case and accents
- **WHEN** a saved line reads "The Café opened at dawn" and the user searches for "cafe"
- **THEN** the search finds that line

### Requirement: Each word of a query matches the start of a word
The last part of each word of a query, as "A query is plain words" splits it, SHALL match any word of a line that starts with it when it has two or more letters or digits. A last part of one letter or digit, and every part before the last, SHALL match only that whole word.

#### Scenario: A longer word in the line
- **WHEN** saved lines read "the light came from above", "two lights" and "the lighthouse keeper", and the user searches for "light"
- **THEN** the search finds all three lines

#### Scenario: The start of a word only
- **WHEN** a saved line reads "a bright morning" and the user searches for "right"
- **THEN** the search doesn't find that line

#### Scenario: One letter
- **WHEN** saved lines read "plan a route" and "avoid the river", and the user searches for "a"
- **THEN** the search finds "plan a route" only

### Requirement: A query is plain words
A query SHALL hold plain words only. Quotes, minus signs, stars, brackets, other punctuation and words such as AND, OR, NOT and NEAR SHALL have no special meaning. White space SHALL separate words. Inside a word, letters, digits, marks and private-use characters SHALL make up its parts, and any other character SHALL separate two parts. Accents and vowel signs are marks. A line SHALL hold a word's parts in a row. Only the first 20 words of a query SHALL count.

#### Scenario: Words that look like operators
- **WHEN** a saved line reads "now or never" and the user searches for "now OR never"
- **THEN** the search finds that line, and the search doesn't fail

#### Scenario: Quotes and a minus sign
- **WHEN** a saved line reads "the lamp and the light" and the user searches for "\"lamp\" -light"
- **THEN** the search finds that line, as a search for "lamp light" does

#### Scenario: An apostrophe inside a word
- **WHEN** saved lines read "don't touch the glass" and "don touched a t-square", and the user searches for "don't"
- **THEN** the search finds "don't touch the glass" only

#### Scenario: A long query
- **WHEN** the user searches for 25 words, and a saved line holds the first 20 of them but not the last 5
- **THEN** the search finds that line

### Requirement: A query without a letter or digit finds nothing
A query that holds no letter or digit, such as an empty query, spaces or punctuation only, SHALL find no line.

#### Scenario: Punctuation only
- **WHEN** the user searches for "?! --"
- **THEN** the search finds no line, and doesn't fail

### Requirement: A line that holds only a sound label is never a result
A saved line whose whole text is one sound label in square brackets, such as "[Music]" or "[Applause]", SHALL NOT be a result. A label inside a longer line SHALL be searched like any other word.

#### Scenario: A label alone
- **WHEN** a saved line reads "[Music]" and the user searches for "music"
- **THEN** the search doesn't find that line

#### Scenario: A label inside a line
- **WHEN** a saved line reads "[Music] Welcome back to the workshop" and the user searches for "music"
- **THEN** the search finds that line

### Requirement: Results come by video, newest watched first
A search's results SHALL be grouped by video. The videos marked watched most recently SHALL come first, and each video's matching lines SHALL come in the order of their start.

#### Scenario: Two videos
- **WHEN** the user searches for "light", which a video watched last week matches at 41:05 and 03:12 and a video watched today matches at 07:48
- **THEN** the results show today's video with its line at 07:48 first, then last week's video with its lines at 03:12 and 41:05

#### Scenario: Saved long ago, watched today
- **WHEN** a video downloaded two weeks ago, with its subtitles saved then, is watched today, another video was saved and watched yesterday, and both match a search
- **THEN** the video watched today comes first

### Requirement: A search returns at most 500 lines
A search SHALL return at most 500 matching lines in all, and SHALL say whether more lines matched. When more matched, the 500 lines SHALL be those of the videos whose subtitles were saved most recently, and of the video that the cap cuts, its latest moments.

#### Scenario: Too many lines
- **WHEN** 800 saved lines of watched videos match a search
- **THEN** the search returns 500 lines and says that more lines matched

#### Scenario: Which lines the cap keeps
- **WHEN** 800 lines match, 300 of a video saved today and 500 of a video saved last month
- **THEN** the search returns the 300 lines of today's video and the latest 200 of last month's by their start, and says that more lines matched

### Requirement: A result holds the video, the line and where the words matched
For each video, a result SHALL hold the video's ID, the details saved with its subtitles and when it was marked watched. For each matching line it SHALL hold the line's ID among the saved lines, its start and end times, its whole text, and where in the text each matched word is, from the word's first character to its last.

#### Scenario: Where the words matched
- **WHEN** the user searches for "light" and a saved line reads "The lighthouse threw its light far"
- **THEN** the result holds that line with the places of "lighthouse" and "light"

### Requirement: The search follows saves and deletes at once
A search SHALL find a video's lines as soon as they are saved, and SHALL stop finding lines as soon as they are replaced or deleted, whatever deletes them, the video's whole saved subtitles included.

#### Scenario: Subtitles deleted
- **WHEN** a watched video's saved subtitles are deleted, and the user searches for a word that only its lines held
- **THEN** the search finds no line

#### Scenario: Lines replaced
- **WHEN** a video's saved lines are replaced by new ones, and the user searches for a word that only the old lines held
- **THEN** the search finds no line of that video

### Requirement: Searching saved subtitles stays on the phone
A search SHALL read only the phone's database. It SHALL send no request and SHALL work without a connection. The app SHALL NOT log a query, its words or its results, and SHALL send none of them anywhere.

#### Scenario: Offline
- **WHEN** the phone has no connection and the user searches for a word in a watched video's saved subtitles
- **THEN** the search finds its lines, and no request leaves the phone

#### Scenario: Logs after a search
- **WHEN** the user searches for "starlight"
- **THEN** no log line holds the query, its words, a line's text, a video's ID or its details
