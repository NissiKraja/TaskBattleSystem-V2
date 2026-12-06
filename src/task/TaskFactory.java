package task;

import common.Task;
import common.TaskType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * Krijon detyrat "interesante". Per llojet qe mund te llogariten
 * (reverse, palindrome, prime, sort, word count) pergjigjja e sakte
 * llogaritet nga kodi, qe te mos kete gabime ne pyetje.
 */
public class TaskFactory {

    /** Nje detyre e gatshme bashke me pergjigjen e sakte. */
    public static class GeneratedTask {
        public final Task task;
        public final String answer;
        GeneratedTask(Task task, String answer) { this.task = task; this.answer = answer; }
    }

    /** Nje pyetje ne banke: lloji, teksti, pergjigjja (null = llogaritet), piket, koha. */
    private static class Q {
        final TaskType type; final String content; final String data; final String answer;
        Q(TaskType type, String content, String data, String answer) {
            this.type = type; this.content = content; this.data = data; this.answer = answer;
        }
    }

    private final List<Q> deck = new ArrayList<>();
    private int nextId = 1;
    private final Random random = new Random();
    private TaskType lastType;

    // Materiale per pyetjet e rastesishme
    private static final String[] SECRET_PHRASES = {
            "Threads never sleep", "Every packet finds its way home", "Keep calm and synchronize",
            "The gateway sees everything", "Latency is never zero", "Hello from the other socket",
            "Serialize all the things", "Trust no client", "The server is always listening",
            "One socket to rule them all", "Ports open doors", "Never block the main thread"
    };
    private static final String[] WORD_POOL = {
            "server", "client", "socket", "thread", "packet", "message", "network", "java", "object",
            "stream", "port", "answer", "player", "task", "score", "fast", "slow", "remote", "random",
            "battle", "the", "a", "sends", "waits", "every", "quickly", "lost", "found", "big", "tiny"
    };
    private static final String PAL_CHARS = "ABCDEFGHKLMNPRSTUVWXYZ";

    public TaskFactory() {
        // ---- REVERSE: mesazhe sekrete te shkruara mbrapsht ----
        reverse("Intercepted packet! Decode this secret message", "retupmoc eht si krowten ehT");
        reverse("A hacker left this note in the server logs", "sgub on ,sdaerht oN");
        reverse("Decode the spy's last transmission", "ajnin si drowssap ehT");
        reverse("This is what the deadlock said", "uoy rof gnitiaw m'I ,em rof gnitiaw er'uoY");
        reverse("Message from the RMI registry", "9901 trop no uoy rof gnitiaw syawla m'I");

        // ---- PALINDROME: fraza te famshme dhe kurthe ----
        palindrome("A man, a plan, a canal: Panama");
        palindrome("Was it a car or a cat I saw?");
        palindrome("Never odd or even");
        palindrome("Distributed systems are fun");
        palindrome("Step on no pets");
        palindrome("Madam, in Eden, I'm Adam");
        palindrome("Race fast, safe racer");  // kurth: duket palindrom por nuk eshte
        palindrome("No lemon, no melon");
        palindrome("Mr. Owl ate my metal worm");
        palindrome("Eva, can I see bees in a cave?");
        palindrome("Rats live on no evil star");

        // ---- PRIME: numra me histori ----
        prime(2027, "2027, the year after this course ends");
        prime(91, "91 (looks prime... does it?)");
        prime(8191, "8191 = 2^13 - 1 (a Mersenne number)");
        prime(2047, "2047 = 2^11 - 1 (another Mersenne number!)");
        prime(561, "561, the first Carmichael number, famous for fooling prime tests");
        prime(1099, "1099, the default Java RMI registry port");
        prime(65537, "65537, the exponent used in almost every RSA key");
        prime(8000, "8000, the port of every server from our exercises");
        prime(1009, "1009, the first prime after 1000?");
        prime(443, "443, the HTTPS port");

        // ---- SORT: numra nga rrjetat ----
        sort("Sort these well-known port numbers (ascending)", 8080, 22, 443, 1099, 80, 5000, 21, 3306);
        sort("Sort these ping times in ms from fastest to slowest", 120, 8, 45, 300, 15, 67, 1);
        sort("Sort these thread IDs in the order they should be served", 42, 7, 19, 3, 88, 25);
        sort("Sort the years: Java (1995), first email (1971), WWW (1991), TCP/IP (1983), RMI (1997)",
                1995, 1971, 1991, 1983, 1997);

        // ---- WORD_COUNT: citate te famshme ----
        words("Leslie Lamport on distributed systems",
                "A distributed system is one in which the failure of a computer you didn't even know existed can render your own computer unusable.");
        words("Rule #1 of networking",
                "There are only two hard things in distributed systems: exactly-once delivery, guaranteed order of messages, and exactly-once delivery.");
        words("Peter Deutsch's first fallacy of distributed computing",
                "The network is reliable. Latency is zero. Bandwidth is infinite.");
        words("A programmer's confession",
                "I had a problem so I used threads now problems two I have.");

        // ---- ARITHMETIC: probleme me logjike ----
        math("A thread pool has 8 threads. Each request takes 250 ms. How many requests per second can it handle at most?", "32");
        math("A server accepts 3 new clients every second. After 20 seconds, 25 have disconnected. How many are still connected?", "35");
        math("A file of 600 MB is sent over a 100 Mbit/s link. How many seconds does it take? (1 byte = 8 bits)", "48");
        math("Solve: (17 + 3) * 4 - 6 / 2", "77");
        math("Solve: 2 + 3 * 4 ^ 2 (^ is power)", "50");
        math("A Semaphore starts with 3 permits. 5 threads call acquire(), then 2 call release(). How many threads are still waiting?", "0");
        math("10 laptops all connect to each other directly. How many connections are there in total?", "45");
        math("An IPv4 address has 32 bits. How many hosts fit in a /24 network (subtract network + broadcast address)?", "254");

        // ---- TRIVIA: rrjeta dhe Java ----
        trivia("Which Java class waits for incoming connections: Socket or ServerSocket?", "ServerSocket");
        trivia("What is the default port of the Java RMI registry?", "1099");
        trivia("Which protocol is connection-oriented: TCP or UDP?", "TCP");
        trivia("Which keyword makes a Java method usable by only one thread at a time?", "synchronized");
        trivia("What does the method serverSocket.accept() do when no client is connecting? (one word)", "blocks|block|waits|wait");
        trivia("Which interface must a class implement so it can be sent with ObjectOutputStream?", "Serializable|java.io.Serializable");
        trivia("What is the name of the situation where two threads wait for each other forever?", "deadlock");
        trivia("What IP address always means 'this computer'?", "127.0.0.1|localhost");
        trivia("Which exception do you get from readObject() when the other side closes the stream?", "EOFException|EOF");

        // ---- Pyetje te RASTESISHME: krijohen te reja ne cdo loje ----
        addRandomQuestions();

        Collections.shuffle(deck, random);
    }

    public boolean hasNext() { return !deck.isEmpty(); }

    public int size() { return deck.size(); }

    /** Merr pyetjen e radhes (pa perseritje brenda nje loje, dhe jo dy here rresht i njejti lloj). */
    public GeneratedTask next() {
        int pick = deck.size() - 1;
        for (int i = deck.size() - 1; i >= 0; i--) {
            if (deck.get(i).type != lastType) { pick = i; break; }
        }
        Q q = deck.remove(pick);
        lastType = q.type;
        int id = nextId++;
        switch (q.type) {
            case REVERSE:
                return make(id, q, "\"" + q.data + "\"", new StringBuilder(q.data).reverse().toString(),
                        5, 30, "Type the message the right way round");
            case PALINDROME:
                return make(id, q, "\"" + q.data + "\"", isPalindrome(q.data) ? "yes" : "no",
                        5, 15, "Ignore spaces/punctuation/case. Answer yes or no");
            case PRIME:
                return make(id, q, q.data, isPrime(Long.parseLong(q.answer)) ? "yes" : "no",
                        10, 25, "Answer yes or no");
            case SORT: {
                List<Integer> nums = Arrays.stream(q.data.split(",")).map(Integer::parseInt).collect(Collectors.toList());
                List<Integer> sorted = new ArrayList<>(nums);
                Collections.sort(sorted);
                String unsorted = nums.stream().map(String::valueOf).collect(Collectors.joining(" "));
                String ans = sorted.stream().map(String::valueOf).collect(Collectors.joining(" "));
                return make(id, q, unsorted, ans, 15, 40, "Numbers separated by spaces, smallest first");
            }
            case WORD_COUNT:
                return make(id, q, "\"" + q.data + "\"", String.valueOf(q.data.trim().split("\\s+").length),
                        10, 30, "A word = anything between spaces");
            case ARITHMETIC:
                return make(id, q, null, q.answer, 15, 45, "Answer with a number");
            case TRIVIA:
            default:
                return make(id, q, null, q.answer, 10, 20, "One word or number");
        }
    }

    private GeneratedTask make(int id, Q q, String data, String answer, int points, int seconds, String hint) {
        String content = data == null ? q.content
                : q.content + (q.content.endsWith("?") ? "" : ":") + "\n    " + data;
        // Pak variacion ne kohe qe raundet te mos jene identike
        int time = seconds + random.nextInt(6);
        return new GeneratedTask(new Task(id, q.type, content, points, time, hint), answer);
    }

    // ---------------------- Shtimi i pyetjeve ----------------------

    private void reverse(String intro, String reversedText) { deck.add(new Q(TaskType.REVERSE, intro, reversedText, null)); }
    private void palindrome(String phrase) { deck.add(new Q(TaskType.PALINDROME, "Is this a palindrome?", phrase, null)); }
    private void prime(long n, String story) { deck.add(new Q(TaskType.PRIME, "Is this number prime?", story, String.valueOf(n))); }
    private void words(String intro, String quote) { deck.add(new Q(TaskType.WORD_COUNT, "How many words? " + intro, quote, null)); }
    private void math(String question, String answer) { deck.add(new Q(TaskType.ARITHMETIC, question, null, answer)); }
    private void trivia(String question, String answer) { deck.add(new Q(TaskType.TRIVIA, question, null, answer)); }

    private void sort(String intro, int... nums) {
        String data = Arrays.stream(nums).mapToObj(String::valueOf).collect(Collectors.joining(","));
        deck.add(new Q(TaskType.SORT, intro, data, null));
    }

    // ---------------------- Pyetjet e rastesishme ----------------------

    /** Shton pyetje me numra/tekste te rastesishem, qe asnje loje te mos jete e njejte. */
    private void addRandomQuestions() {
        for (int i = 0; i < 3; i++) randomPrime();
        for (int i = 0; i < 2; i++) randomSort();
        for (int i = 0; i < 4; i++) randomMath();
        for (int i = 0; i < 2; i++) randomPalindrome();
        for (int i = 0; i < 2; i++) randomWordCount();
        List<String> phrases = new ArrayList<>(Arrays.asList(SECRET_PHRASES));
        Collections.shuffle(phrases, random);
        reverse("Decode this freshly intercepted message", new StringBuilder(phrases.get(0)).reverse().toString());
        reverse("A random packet arrived backwards. Fix it", new StringBuilder(phrases.get(1)).reverse().toString());
    }

    /** Numer i rastesishem: gjysma e rasteve i thjeshte, gjysma i perbere (por jo me 2, 3 ose 5). */
    private void randomPrime() {
        long n;
        if (random.nextBoolean()) {
            n = 101 + random.nextInt(9800);
            while (!isPrime(n)) n++;
        } else {
            do {
                n = 101 + random.nextInt(9800);
            } while (isPrime(n) || n % 2 == 0 || n % 3 == 0 || n % 5 == 0);
        }
        prime(n, String.valueOf(n));
    }

    private void randomSort() {
        int count = 6 + random.nextInt(3);
        int[] nums = random.ints(1, 1000).distinct().limit(count).toArray();
        sort("Sort these random numbers (ascending)", nums);
    }

    private void randomMath() {
        int a = 2 + random.nextInt(19), b = 2 + random.nextInt(9), c = 2 + random.nextInt(9), d = 1 + random.nextInt(20);
        switch (random.nextInt(6)) {
            case 0:
                math("Solve: " + a + " + " + b + " * " + c, String.valueOf(a + b * c));
                break;
            case 1:
                math("Solve: (" + a + " + " + b + ") * " + c + " - " + d, String.valueOf((a + b) * c - d));
                break;
            case 2:
                math("Solve: " + a + " * " + b + " - " + c + " * " + d, String.valueOf(a * b - c * d));
                break;
            case 3: {
                int[] options = {100, 125, 200, 250, 500};
                int ms = options[random.nextInt(options.length)];
                math("A thread pool has " + a + " threads and each request takes " + ms
                        + " ms. How many requests per second can it handle at most?", String.valueOf(a * 1000 / ms));
                break;
            }
            case 4:
                math("A server receives " + a + " requests every second. How many requests does it receive in "
                        + b + " minutes?", String.valueOf(a * b * 60));
                break;
            default:
                math(c + " players each answer " + b + " questions correctly. Every correct answer is worth " + d
                        + " points. How many points do they earn in total?", String.valueOf(c * b * d));
        }
    }

    /** Kod i rastesishem: ose palindrom i vertete, ose palindrom me nje shkronje te ndryshuar (kurth). */
    private void randomPalindrome() {
        int half = 3 + random.nextInt(3);
        StringBuilder left = new StringBuilder();
        for (int i = 0; i < half; i++) left.append(PAL_CHARS.charAt(random.nextInt(PAL_CHARS.length())));
        String middle = random.nextBoolean() ? String.valueOf(PAL_CHARS.charAt(random.nextInt(PAL_CHARS.length()))) : "";
        StringBuilder word = new StringBuilder(left).append(middle).append(new StringBuilder(left).reverse());
        if (random.nextBoolean()) {
            int pos = random.nextInt(half);
            char old = word.charAt(pos);
            char repl;
            do {
                repl = PAL_CHARS.charAt(random.nextInt(PAL_CHARS.length()));
            } while (repl == old);
            word.setCharAt(pos, repl);
        }
        palindrome(word.toString());
    }

    private void randomWordCount() {
        int n = 7 + random.nextInt(9);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) s.append(' ');
            s.append(WORD_POOL[random.nextInt(WORD_POOL.length)]);
        }
        s.setCharAt(0, Character.toUpperCase(s.charAt(0)));
        s.append('.');
        words("A randomly generated sentence", s.toString());
    }

    // ---------------------- Llogaritjet ----------------------

    static boolean isPalindrome(String s) {
        String clean = s.toLowerCase().replaceAll("[^a-z0-9]", "");
        return new StringBuilder(clean).reverse().toString().equals(clean);
    }

    static boolean isPrime(long n) {
        if (n < 2) return false;
        for (long i = 2; i * i <= n; i++) {
            if (n % i == 0) return false;
        }
        return true;
    }
}
