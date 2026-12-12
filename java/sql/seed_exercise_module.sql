USE `java_study_system`;

INSERT INTO `exercise_question` (`category_code`, `difficulty`, `title`, `prompt`, `hint`, `reference_answer`, `analysis`, `score`, `status`, `deleted`)
VALUES
('syntax', 'easy', '控制台输出个人信息',
 '请编写一个 Java 程序，在控制台输出你的姓名、学习方向和一句学习目标说明。要求使用 `public class` 与 `main` 方法，并保证程序可直接运行。',
 '可以使用多条 `System.out.println` 语句分别输出信息。',
 'public class PersonalInfoPrinter {
    public static void main(String[] args) {
        System.out.println("姓名：张三");
        System.out.println("学习方向：Java 后端开发");
        System.out.println("目标：三个月内完成 Java 基础与项目实战");
    }
}',
 '本题重点是掌握 Java 程序的基本结构，包括类定义、主方法入口以及标准输出。只要代码结构完整、输出清晰即可。',
 100, 'ENABLED', 0),

('oop', 'medium', '设计 Student 类并输出对象信息',
 '请定义一个 `Student` 类，包含 `name` 和 `score` 两个字段，并通过构造方法完成初始化。在 `main` 方法中创建一个对象并输出学生姓名与成绩。',
 '可以在同一个文件中定义测试类，并通过对象访问字段或方法输出。',
 'class Student {
    private String name;
    private int score;

    public Student(String name, int score) {
        this.name = name;
        this.score = score;
    }

    public String getName() {
        return name;
    }

    public int getScore() {
        return score;
    }
}

public class StudentDemo {
    public static void main(String[] args) {
        Student student = new Student("Alice", 95);
        System.out.println("姓名：" + student.getName());
        System.out.println("成绩：" + student.getScore());
    }
}',
 '本题考查面向对象的基本能力：封装字段、定义构造方法、创建对象并调用成员方法。若能体现封装思想，得分会更高。',
 100, 'ENABLED', 0),

('collection', 'medium', '统计 List 中偶数个数',
 '请编写一个 Java 程序，创建一个整数 `List`，统计其中偶数的个数并输出结果。要求体现集合遍历过程。',
 '可以使用 `for` 循环或增强 `for` 遍历集合，并通过 `% 2 == 0` 判断偶数。',
 'import java.util.Arrays;
import java.util.List;

public class EvenCounter {
    public static void main(String[] args) {
        List<Integer> numbers = Arrays.asList(1, 2, 3, 4, 6, 7, 8);
        int count = 0;
        for (Integer number : numbers) {
            if (number % 2 == 0) {
                count++;
            }
        }
        System.out.println("偶数个数：" + count);
    }
}',
 '本题关注集合创建、遍历和条件统计三部分。若代码能正确创建 `List`、遍历并累加结果，即可较好完成题目。',
 100, 'ENABLED', 0),

('exception', 'hard', '封装除法并处理除零异常',
 '请编写一个 Java 程序，定义一个方法执行两个整数相除。当除数为 0 时，捕获异常并输出友好提示；否则输出计算结果。',
 '可以使用 `try-catch` 捕获 `ArithmeticException`。建议把除法逻辑封装成独立方法。',
 'public class DivideDemo {
    public static void main(String[] args) {
        divide(10, 2);
        divide(8, 0);
    }

    private static void divide(int a, int b) {
        try {
            int result = a / b;
            System.out.println("结果：" + result);
        } catch (ArithmeticException ex) {
            System.out.println("除数不能为 0，请检查输入参数");
        }
    }
}',
 '本题考查异常处理意识。关键点包括：封装方法、在异常场景下避免程序崩溃、给出可理解的错误提示。',
 100, 'ENABLED', 0)
ON DUPLICATE KEY UPDATE
`hint` = VALUES(`hint`),
`reference_answer` = VALUES(`reference_answer`),
`analysis` = VALUES(`analysis`),
`score` = VALUES(`score`),
`status` = VALUES(`status`),
`deleted` = VALUES(`deleted`);
