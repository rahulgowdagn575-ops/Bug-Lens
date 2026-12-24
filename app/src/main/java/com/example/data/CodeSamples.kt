package com.example.data

import com.example.model.CodeLanguage
import com.example.model.SampleSnippet

object CodeSamples {
    val all: List<SampleSnippet> = listOf(
        SampleSnippet(
            id = "py_avg_scores",
            title = "Student Average Calculator",
            subtitle = "ZeroDivision, mutable default list & wrong operator precedence",
            language = CodeLanguage.PYTHON,
            difficulty = "Beginner",
            bugHintCount = 3,
            code = """
def add_score(score, scores=[]):
    scores.append(score)
    return scores

def calc_average(items):
    total = 0
    for i in range(len(items) + 1):
        total = total + items[i]
    avg = total / len(items)
    return avg

def grade_label(score):
    if score >= 90:
        return "A"
    elif score >= 80:
        return "B"
    elif score >= 70:
        return "C"
    elif score = 60:
        return "D"
    else:
        return "F"

s1 = add_score(85)
s2 = add_score(92)
print("Average:", calc_average([]))
print("Grade:", grade_label(s2[0]))
            """.trimIndent()
        ),
        SampleSnippet(
            id = "kt_user_repo",
            title = "Safe User Formatter",
            subtitle = "Unsafe !!, off-by-one loop & swallowed exception",
            language = CodeLanguage.KOTLIN,
            difficulty = "Intermediate",
            bugHintCount = 3,
            code = """
data class User(val name: String?, val scores: List<Int>)

fun formatTopScores(users: List<User>): String {
    var result = ""
    for (i in 0..users.size) {
        val user = users[i]
        val upper = user.name!!.uppercase()
        try {
            val avg = user.scores.sum() / user.scores.size
            result += "${'$'}upper: ${'$'}avg\n"
        } catch (e: Exception) {
        }
    }
    return result
}
            """.trimIndent()
        ),
        SampleSnippet(
            id = "js_async_cart",
            title = "Async Shopping Cart Total",
            subtitle = "Missing await, loose equality & string concatenation bug",
            language = CodeLanguage.JAVASCRIPT,
            difficulty = "Intermediate",
            bugHintCount = 3,
            code = """
async function getDiscount(code) {
  return code == "SAVE10" ? 0.1 : 0;
}

async function checkoutTotal(items, promoCode) {
  let subtotal = 0;
  for (let i = 0; i <= items.length; i++) {
    subtotal += items[i].price;
  }
  const discount = getDiscount(promoCode);
  const tax = "0.08";
  const total = subtotal * (1 - discount) + subtotal * tax;
  return total.toFixed(2);
}
            """.trimIndent()
        ),
        SampleSnippet(
            id = "java_login",
            title = "Java Auth & File Reader",
            subtitle = "String == comparison, null risk & unclosed BufferedReader",
            language = CodeLanguage.JAVA,
            difficulty = "Intermediate",
            bugHintCount = 3,
            code = """
import java.io.*;

public class AuthHelper {
    public boolean isAdmin(String role) {
        if (role == "ADMIN") {
            return true;
        }
        return false;
    }

    public String readToken(String path) throws IOException {
        BufferedReader reader = new BufferedReader(new FileReader(path));
        String token = reader.readLine();
        if (token.trim().isEmpty()) {
            return null;
        }
        return token;
    }
}
            """.trimIndent()
        ),
        SampleSnippet(
            id = "cpp_buffer",
            title = "C++ Array Max Finder",
            subtitle = "Uninitialized max, out-of-bounds read & memory leak",
            language = CodeLanguage.CPP,
            difficulty = "Advanced",
            bugHintCount = 3,
            code = """
#include <iostream>

int findMax(int n) {
    int* arr = new int[n];
    int maxVal;
    for (int i = 0; i <= n; i++) {
        arr[i] = i * 3;
        if (arr[i] > maxVal) {
            maxVal = arr[i];
        }
    }
    return maxVal;
}

int main() {
    std::cout << findMax(5) << std::endl;
    return 0;
}
            """.trimIndent()
        ),
        SampleSnippet(
            id = "sql_orders",
            title = "SQL Revenue Query & Filter",
            subtitle = "SQL injection risk, missing GROUP BY & NULL trap",
            language = CodeLanguage.SQL,
            difficulty = "Intermediate",
            bugHintCount = 3,
            code = """
-- Dynamic lookup constructed via string interpolation:
SELECT customer_name, COUNT(order_id), SUM(amount)
FROM orders
WHERE status != 'CANCELLED'
  AND deleted_at = NULL
  AND customer_name = '${'$'}userInput'
ORDER BY SUM(amount) DESC;
            """.trimIndent()
        )
    )
}
