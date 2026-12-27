package com.example.pageapp.counted;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/** The site's database, counting how often a connection is asked for; it can also play a database that is down. */
public class CountedConnections extends DelegatingDataSource {

    private final AtomicInteger taken = new AtomicInteger();
    private volatile boolean down;

    CountedConnections(DataSource database) {
        super(database);
    }

    @Override
    public Connection getConnection() throws SQLException {
        taken.incrementAndGet();
        if (down) {
            throw new SQLException("the database is down");
        }
        return super.getConnection();
    }

    /** How many connections were asked for since the last call. */
    public int takenSinceLastAsked() {
        return taken.getAndSet(0);
    }

    public void setDown(boolean down) {
        this.down = down;
    }
}
