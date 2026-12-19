package com.nasrotech.exposphere;

import com.nasrotech.exposphere.security.ConsolePasswordInput;
import com.nasrotech.exposphere.security.CreateAdminCommand;
import com.nasrotech.exposphere.serviceImpl.DevContentSeeder;
import com.nasrotech.exposphere.utils.SamplePhotos;
import com.nasrotech.exposphere.security.PasswordInput;
import com.nasrotech.exposphere.security.StdinPasswordInput;
import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class ExposphereApplication {

    public static void main(String[] args) throws java.io.IOException {
        if (args.length > 0 && SamplePhotos.COMMAND.equals(args[0])) {
            // Image build only (free-plan demo): no application context, no database.
            int count = SamplePhotos.prepare(java.nio.file.Path.of(args.length > 1 ? args[1] : "dev-seed"));
            System.out.println(count + " sample photos prepared.");
            System.exit(count > 0 ? 0 : 1);
        }
        if (args.length > 0 && CreateAdminCommand.NAME.equals(args[0])) {
            System.exit(createAdmin(args));
        }
        if (args.length > 0 && DevContentSeeder.NAME.equals(args[0])) {
            System.exit(seedDevContent(args));
        }
        SpringApplication.run(ExposphereApplication.class, args);
    }

    /** Starts the application for a command: no web server, so no web-only beans (tested in CreateAdminStartupTest). */
    public static ConfigurableApplicationContext startForCommand(String[] args) {
        SpringApplication app = new SpringApplication(ExposphereApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        return app.run(args);
    }

    /** The development seed command (5.2): starts without the web server, seeds the development database, exits. */
    private static int seedDevContent(String[] args) {
        ConfigurableApplicationContext context = startForCommand(args);
        int code = context.getBean(DevContentSeeder.class).run(args, System.out);
        return SpringApplication.exit(context, () -> code);
    }

    /** The one-off create-admin command (4.1): starts without the web server, creates the account, exits. */
    private static int createAdmin(String[] args) {
        ConfigurableApplicationContext context = startForCommand(args);
        PasswordInput input = Arrays.asList(args).contains("--password-stdin")
                ? new StdinPasswordInput(System.in)
                : new ConsolePasswordInput(System.console());
        int code = context.getBean(CreateAdminCommand.class).run(args, input, System.out);
        return SpringApplication.exit(context, () -> code);
    }
}
