package com.oreumit.yuramit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// @SpringBootApplication은 YuramitApiApplication의 패키지 아래만 찾는다.
// 폴더와 package 줄이 달라도 javac는 컴파일하므로(예: 이름을 바꾸기 전에 딴 브랜치를 rebase해
// com/oreumit/yuramit/ 폴더에 들어온 파일의 package 줄이 옛 패키지로 남은 경우),
// 그 밖에 놓인 컨트롤러·@Component·@Configuration은 빌드는 되지만 빈으로 등록되지 않는다.
// 컴파일된 클래스 파일은 package 줄대로 놓이므로 출력 폴더를 훑어 그런 클래스를 찾는다.
class PackageLayoutTest {

  private static final String BASE_PACKAGE = YuramitApiApplication.class.getPackageName();

  @Test
  @DisplayName("메인 클래스는 모두 @SpringBootApplication이 찾는 com.oreumit.yuramit 아래에 있다")
  void mainClassesLiveUnderBasePackage() throws Exception {
    List<String> classes = compiledClassNames(YuramitApiApplication.class);

    assertThat(classes).contains(YuramitApiApplication.class.getName());
    assertThat(outsideBasePackage(classes)).as("com.oreumit.yuramit 밖에 있는 클래스").isEmpty();
  }

  @Test
  @DisplayName("테스트 클래스도 모두 com.oreumit.yuramit 아래에 있다")
  void testClassesLiveUnderBasePackage() throws Exception {
    List<String> classes = compiledClassNames(PackageLayoutTest.class);

    assertThat(classes).contains(PackageLayoutTest.class.getName());
    assertThat(outsideBasePackage(classes)).as("com.oreumit.yuramit 밖에 있는 클래스").isEmpty();
  }

  private static List<String> outsideBasePackage(List<String> classes) {
    return classes.stream().filter(name -> !name.startsWith(BASE_PACKAGE + ".")).toList();
  }

  // anchor가 들어 있는 클래스 출력 폴더(Gradle이면 build/classes/java/main 또는 test)의
  // 모든 클래스 이름을 돌려준다. 폴더가 아니면(jar 등) 검사할 수 없으므로 실패시킨다.
  private static List<String> compiledClassNames(Class<?> anchor) throws Exception {
    Path root = Path.of(anchor.getProtectionDomain().getCodeSource().getLocation().toURI());
    assertThat(root).isDirectory();
    try (Stream<Path> files = Files.walk(root)) {
      return files
          .filter(path -> path.toString().endsWith(".class"))
          .map(path -> root.relativize(path).toString())
          .map(name -> name.substring(0, name.length() - ".class".length()))
          .map(name -> name.replace(File.separatorChar, '.'))
          .sorted()
          .toList();
    }
  }
}
