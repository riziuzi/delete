// One short question from the student's own subject, before a small block begins. Only facts that nobody argues about.
// Each line: question, the right answer, two wrong ones, and one sentence that explains it.
const ASK = (() => {
  const B = {
    polity: [/polit|constitution|civic|\blaw\b|governance/i, [
      ['Which part of the Constitution contains the Fundamental Rights?', 'Part III', 'Part IV', 'Part II', 'They are in Part III, from Article 12 to Article 35.'],
      ['Who appoints the Chief Justice of India?', 'The President', 'The Prime Minister', 'The Speaker of the Lok Sabha', 'The President appoints the judges of the Supreme Court.'],
      ['Which article promises equality before the law?', 'Article 14', 'Article 19', 'Article 21', 'Article 14 stands at the beginning of the Right to Equality.'],
      ['Who presides over the Rajya Sabha?', 'The Vice President', 'The President', 'The Speaker', 'The Vice President is its chairman.'],
      ['Which amendment added the words "socialist" and "secular" to the Preamble?', 'The 42nd', 'The 44th', 'The 1st', 'It was the 42nd Amendment of 1976.'],
      ['Which article lets you go directly to the Supreme Court for your Fundamental Rights?', 'Article 32', 'Article 226', 'Article 368', 'Article 226 is the same way to a High Court.'],
      ['How long is the normal term of the Lok Sabha?', 'Five years', 'Six years', 'Four years', 'Members of the Rajya Sabha stay for six years.'],
      ['In which part are the Directive Principles?', 'Part IV', 'Part III', 'Part V', 'They are in Part IV, right after the Fundamental Rights.']]],
    history: [/histor/i, [
      ['In which year was the Battle of Plassey?', '1757', '1764', '1857', 'The Battle of Buxar followed in 1764.'],
      ['Who founded the Maurya Empire?', 'Chandragupta Maurya', 'Ashoka', 'Bindusara', 'Bindusara was his son, and Ashoka his grandson.'],
      ['In which year did the Dandi March begin?', '1930', '1920', '1942', 'Gandhi began it in March 1930, against the salt tax.'],
      ['In which year did the Quit India Movement begin?', '1942', '1930', '1919', 'It began in August 1942.'],
      ['Who wrote the Arthashastra?', 'Kautilya', 'Kalidasa', 'Panini', 'Kautilya is also known as Chanakya.'],
      ['Who won the First Battle of Panipat in 1526?', 'Babur', 'Ibrahim Lodi', 'Akbar', 'Babur defeated Ibrahim Lodi, and the Mughal Empire began.'],
      ['In which year was the Jallianwala Bagh massacre?', '1919', '1909', '1930', 'It happened in Amritsar on 13 April 1919.']]],
    geography: [/geograph|\bgeo\b/i, [
      ['Which line runs through the middle of India?', 'The Tropic of Cancer', 'The Equator', 'The Tropic of Capricorn', 'It passes through eight states, from Gujarat to Mizoram.'],
      ['Which is the longest river of peninsular India?', 'The Godavari', 'The Krishna', 'The Kaveri', 'It is about 1465 kilometres long.'],
      ['Which soil is best known for cotton?', 'Black soil', 'Red soil', 'Laterite soil', 'Black soil holds water for a long time.'],
      ['Which part of the Earth is liquid?', 'The outer core', 'The crust', 'The inner core', 'The inner core is solid, although it is hotter.'],
      ['Which gas makes up most of the air?', 'Nitrogen', 'Oxygen', 'Carbon dioxide', 'About 78 of 100 parts of the air are nitrogen.'],
      ['Which monsoon brings most of the rain to India?', 'The south-west monsoon', 'The north-east monsoon', 'Both bring the same', 'It blows from June to September.'],
      ['Where are day and night about equally long all year?', 'At the Equator', 'At the poles', 'At the Tropic of Cancer', 'The further you go from it, the more they change.']]],
    economy: [/econom|commerce|financ|account|business/i, [
      ['Who sets the repo rate in India?', 'The Reserve Bank of India', 'The Finance Ministry', 'SEBI', 'Its Monetary Policy Committee decides it.'],
      ['Which of these is an indirect tax?', 'GST', 'Income tax', 'Corporation tax', 'You pay GST with the price, and the seller hands it on.'],
      ['Who watches over the stock market in India?', 'SEBI', 'NABARD', 'The Finance Commission', 'SEBI is the Securities and Exchange Board of India.'],
      ['What is it called when prices in general go up?', 'Inflation', 'Deflation', 'Depreciation', 'Deflation is the opposite: prices in general go down.'],
      ['The repo rate goes up. What happens to loans?', 'They become more expensive', 'They become cheaper', 'Nothing changes', 'Banks pay more for money, and so do their customers.'],
      ['What does GDP measure?', 'The value of what a country produces', 'The money a government owns', 'What a country sells abroad', 'It counts all final goods and services of a year.']]],
    maths: [/math|calculus|algebra|geometr|quant|statist|trigon/i, [
      ['What is the derivative of x²?', '2x', 'x', '2', 'The power comes to the front and goes down by one.'],
      ['How much is sin 30°?', '1/2', '√3/2', '1', 'cos 60° has the same value.'],
      ['How much is log₁₀ 1000?', '3', '10', '100', 'Because 10 to the power of 3 is 1000.'],
      ['Which numbers solve x² − 5x + 6 = 0?', '2 and 3', '1 and 6', '−2 and −3', 'Their sum is 5, and their product is 6.'],
      ['How many diagonals does a pentagon have?', '5', '7', '10', 'The formula is n(n − 3) / 2.'],
      ['You throw a die. How likely is an even number?', '1/2', '1/3', '1/6', 'Three of the six numbers are even.'],
      ['How much is 15 % of 200?', '30', '15', '45', '10 % are 20, and 5 % are 10.']]],
    physics: [/physic/i, [
      ['What is the unit of force?', 'Newton', 'Joule', 'Watt', 'Joule belongs to energy, and watt to power.'],
      ['A ball flies straight up. How fast is it at the highest point?', 'It stands still for a moment', 'As fast as at the start', 'Half as fast', 'Its speed is zero there, but gravity still pulls.'],
      ['The speed doubles. What happens to the kinetic energy?', 'It becomes four times as large', 'It doubles', 'It stays the same', 'In ½mv² the speed is squared.'],
      ['Where is light the fastest?', 'In empty space', 'In water', 'In glass', 'It is slower in everything else.'],
      ['Which of these has a direction?', 'Velocity', 'Mass', 'Temperature', 'It is a vector, and the others are only numbers.'],
      ['Which law of Newton is F = ma?', 'The second', 'The first', 'The third', 'The first is about rest, and the third about pairs of forces.']]],
    chemistry: [/chem/i, [
      ['What is the pH of pure water at 25 °C?', '7', '0', '14', 'Below 7 is acidic, and above 7 is basic.'],
      ['What does the atomic number count?', 'The protons', 'The neutrons', 'Protons and neutrons', 'Together they give the mass number.'],
      ['What is the symbol of sodium?', 'Na', 'So', 'S', 'It comes from the Latin word natrium.'],
      ['How many electrons fit into the first shell?', '2', '8', '18', 'The rule is 2n².'],
      ['In which bond do atoms share electrons?', 'Covalent', 'Ionic', 'Metallic', 'In an ionic bond one atom gives electrons to the other.'],
      ['What happens to electrons when something is oxidised?', 'They are lost', 'They are gained', 'Nothing', 'When it gains them, it is reduced.']]],
    biology: [/biolog|\bbio\b|botan|zoolog|\bneet\b|anatom|medic/i, [
      ['Where does a cell get most of its energy?', 'In the mitochondria', 'In the nucleus', 'In the ribosomes', 'They make ATP, which the cell uses as energy.'],
      ['Which blood cells fight infections?', 'The white ones', 'The red ones', 'The platelets', 'Red cells carry oxygen, and platelets close wounds.'],
      ['How many chromosomes does a human body cell have?', '46', '23', '48', 'They come in 23 pairs.'],
      ['Which part of a plant carries water upwards?', 'The xylem', 'The phloem', 'The stomata', 'The phloem carries the sugar.'],
      ['Which organ makes insulin?', 'The pancreas', 'The liver', 'The kidney', 'Insulin brings the sugar down in the blood.'],
      ['Where does photosynthesis happen?', 'In the chloroplasts', 'In the roots', 'In the mitochondria', 'Their green colour is chlorophyll.']]],
    english: [/english|grammar|vocab|ielts|toefl/i, [
      ['She ___ to school every day.', 'goes', 'go', 'going', 'With he, she and it the verb gets an s.'],
      ['Neither of the boys ___ ready.', 'is', 'are', 'were', 'Neither counts as one.'],
      ['Which word is spelled correctly?', 'accommodate', 'accomodate', 'acommodate', 'It has a double c and a double m.'],
      ['Which word means the opposite of "scarce"?', 'plentiful', 'rare', 'careful', 'Scarce means that there is only little of it.'],
      ['Which of these is an adverb?', 'quickly', 'quick', 'quickness', 'It says how something is done.']]],
    computer: [/comput|program|coding|\bcode\b|java|python|\bdsa\b|\bcs\b|software|algorithm/i, [
      ['What is the binary number 1010?', '10', '8', '12', 'It is 8 + 2.'],
      ['What comes out of a stack first?', 'What went in last', 'What went in first', 'The smallest one', 'A queue gives back first what went in first.'],
      ['How many steps does binary search need for 1000 sorted items?', 'About 10', 'About 100', 'About 500', 'Each step halves what is left.'],
      ['How many bits does one byte have?', '8', '4', '16', 'So one byte can hold 256 different values.'],
      ['Which one protects what you send to a website?', 'HTTPS', 'HTTP', 'FTP', 'The S stands for secure.']]],
    reason: [/csat|reason|aptitude|logic|\bcat\b|puzzle/i, [
      ['Which number comes next? 2, 6, 12, 20 …', '30', '28', '26', 'The steps are 4, 6, 8 and then 10.'],
      ['Today is Monday. Which day is it in 10 days?', 'Thursday', 'Wednesday', 'Friday', 'After 7 days it is Monday again, and 3 more are left.'],
      ['A train of 100 metres passes a pole in 10 seconds. How fast is it?', '36 km/h', '10 km/h', '100 km/h', '10 metres a second are 36 kilometres an hour.'],
      ['Which letter comes next? A, C, F, J …', 'O', 'N', 'M', 'The steps are 2, 3, 4 and then 5.'],
      ['Which angle do the hands of a clock make at 3 o\'clock?', '90°', '60°', '120°', 'From one number to the next there are 30°.']]],
    mind: [/^$/, [
      ['What makes you remember a page the longest?', 'Closing the book and saying it aloud', 'Reading it again', 'Underlining it', 'Remembering it yourself is the practice that counts.'],
      ['You want to learn ten pages. What works better?', 'Two pages on five days', 'Ten pages on one evening', 'It makes no difference', 'Small parts on several days stay for longer.'],
      ['What does a full night of sleep do for what you learned?', 'It makes it stay', 'It makes you forget it', 'Nothing', 'While you sleep, the brain stores what you learned.']]],
  };
  const kind = s => Object.keys(B).find(k => B[k][0].test(s || '')) || 'mind';
  // another one each time; the answers are mixed
  function of(sub) { const k = kind(sub), l = B[k][1]; let n = 0; try { n = +(localStorage.getItem('bamboo-ask-' + k) || Math.floor(Date.now() / 864e5)); localStorage.setItem('bamboo-ask-' + k, n + 1); } catch (e) { n = Math.floor(Date.now() / 1000); } const q = l[n % l.length], o = [q[1], q[2], q[3]], t = n % 3; [o[0], o[t]] = [o[t], o[0]]; return { q: q[0], o, r: o.indexOf(q[1]), e: q[4], k }; }
  return { of, kind, B };
})();
