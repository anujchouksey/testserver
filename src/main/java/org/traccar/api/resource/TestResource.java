package org.traccar.api.resource;

import org.traccar.api.BaseResource;
import org.traccar.model.Device;
import org.traccar.model.Position;
import org.traccar.model.User;
import org.traccar.storage.StorageException;
import org.traccar.storage.query.Columns;
import org.traccar.storage.query.Condition;
import org.traccar.storage.query.Request;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Path("test")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TestResource extends BaseResource {

    private static final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> task;
    private static final List<SimDevice> simulationDevices = new ArrayList<>();

    static {
        // Mumbai - Truck (Moving Normal)
        simulationDevices
                .add(new SimDevice("MH-12-TR-9999", "Truck Mumbai", 19.0760, 72.8777, 90, 40, "moving", "truck"));
        // Delhi - Bus (Overspeeding)
        simulationDevices
                .add(new SimDevice("DL-01-BUS-0001", "Bus Delhi Exp", 28.6139, 77.2090, 180, 130, "speeding", "bus"));
        // Bangalore - Car (Stopped/Idle)
        simulationDevices
                .add(new SimDevice("KA-05-EQ-1234", "Car Bangalore", 12.9716, 77.5946, 0, 0, "stopped", "car"));
        // Chennai - Bike (Moving)
        simulationDevices
                .add(new SimDevice("TN-09-BK-5555", "Bike Chennai", 13.0827, 80.2707, 270, 35, "moving", "motorcycle"));
        // Hyderabad - Van (SOS Alarm)
        simulationDevices
                .add(new SimDevice("TS-08-VN-7777", "Van Hyderabad", 17.3850, 78.4867, 45, 50, "alarm_sos", "van"));
        // Kolkata - Truck (Low Battery)
        simulationDevices.add(
                new SimDevice("WB-02-TR-1111", "Truck Kolkata", 22.5726, 88.3639, 135, 45, "alarm_battery", "truck"));
        // Pune - Car (Offline/No Updates) - Simulating Gap
        simulationDevices
                .add(new SimDevice("MH-14-CR-0000", "Car Pune Offline", 18.5204, 73.8567, 0, 0, "offline", "car"));
    }

    static class SimDevice {
        String uniqueId;
        String name;
        double lat;
        double lon;
        double course;
        double speed;
        String profile;
        String category;

        SimDevice(String uniqueId, String name, double lat, double lon, double course, double speed, String profile,
                String category) {
            this.uniqueId = uniqueId;
            this.name = name;
            this.lat = lat;
            this.lon = lon;
            this.course = course;
            this.speed = speed;
            this.profile = profile;
            this.category = category;
        }
    }

    @POST
    public Response generate() throws StorageException {
        permissionsService.checkAdmin(getUserId());

        if (task != null && !task.isCancelled()) {
            return Response.ok("Simulation already running").build();
        }

        // 1. Create Devices first (Synchronously)
        for (SimDevice sim : simulationDevices) {
            try {
                Device device = storage.getObject(Device.class, new Request(
                        new Columns.All(),
                        new Condition.Equals("uniqueId", sim.uniqueId)));

                if (device == null) {
                    device = new Device();
                    device.setName(sim.name);
                    device.setUniqueId(sim.uniqueId);
                    device.setCategory(sim.category);
                    device.setLastUpdate(new Date());
                    device.setStatus(Device.STATUS_OFFLINE);
                    device.setId(storage.addObject(device, new Request(new Columns.Exclude("id"))));
                    storage.addPermission(
                            new org.traccar.model.Permission(User.class, getUserId(), Device.class, device.getId()));
                }
            } catch (Exception e) {
            }
        }

        // 2. Schedule Real-time Simulation
        task = executor.scheduleAtFixedRate(new Runnable() {
            private final Random random = new Random();
            private final HttpClient client = HttpClient.newHttpClient();
            private long tick = 0;

            @Override
            public void run() {
                try {
                    tick++;
                    long now = System.currentTimeMillis() / 1000;

                    for (SimDevice device : simulationDevices) {
                        if ("offline".equals(device.profile)) {
                            if (tick > 1)
                                continue;
                        }

                        if ("moving".equals(device.profile) || "speeding".equals(device.profile)
                                || device.profile.startsWith("alarm")) {
                            double scalar = (device.speed / 3600.0) * 5.0 / 111000.0;
                            device.lat += Math.cos(Math.toRadians(device.course)) * scalar;
                            device.lon += Math.sin(Math.toRadians(device.course)) * scalar;
                            device.course += random.nextDouble() * 10 - 5;
                        }

                        StringBuilder url = new StringBuilder(String.format(
                                "http://localhost:5055/?id=%s&lat=%.6f&lon=%.6f&timestamp=%d&speed=%.2f&heading=%.2f",
                                device.uniqueId, device.lat, device.lon, now, device.speed * 0.539957, device.course));

                        if ("alarm_sos".equals(device.profile)) {
                            if (tick % 12 == 0)
                                url.append("&alarm=sos");
                        } else if ("alarm_battery".equals(device.profile)) {
                            url.append("&alarm=lowBattery");
                        } else if ("stopped".equals(device.profile)) {
                            url.append("&ignition=false");
                        } else {
                            url.append("&ignition=true");
                        }

                        HttpRequest request = HttpRequest.newBuilder()
                                .uri(URI.create(url.toString()))
                                .POST(HttpRequest.BodyPublishers.noBody())
                                .build();
                        client.send(request, HttpResponse.BodyHandlers.discarding());
                    }
                } catch (Exception e) {
                }
            }
        }, 0, 5, TimeUnit.SECONDS);

        // 3. Generate History (Async) for All Devices
        new Thread(() -> {
            try {
                for (SimDevice sim : simulationDevices) {
                    Device device = storage.getObject(Device.class,
                            new Request(new Columns.All(), new Condition.Equals("uniqueId", sim.uniqueId)));
                    if (device != null) {
                        generateHistory(device, sim, 7); // 7 Days
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();

        return Response.ok().build();
    }

    private void generateHistory(Device device, SimDevice sim, int days) throws StorageException {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -days);

        Date endDate = new Date();
        Random random = new Random();
        double lat = sim.lat;
        double lon = sim.lon;

        // Loop every 5 mins
        while (cal.getTime().before(endDate)) {
            cal.add(Calendar.MINUTE, 5);
            int hour = cal.get(Calendar.HOUR_OF_DAY);

            Position pos = new Position("manual");
            pos.setDeviceId(device.getId());
            pos.setTime(cal.getTime());
            pos.setValid(true);

            boolean isMoving = false;

            // Profile Logic
            if ("stopped".equals(sim.profile)) {
                isMoving = false; // Always stopped
            } else if ("offline".equals(sim.profile)) {
                // Skip if hour is even to simulate gaps
                if (hour % 2 == 0)
                    continue;
                isMoving = true;
            } else {
                // Default Moving Pattern: 8am-8pm
                isMoving = (hour >= 8 && hour < 20);
            }

            if (isMoving) {
                // Speed logic
                double currentSpeed = sim.speed;
                if ("speeding".equals(sim.profile) && random.nextBoolean()) {
                    currentSpeed += 20; // boost speed
                }

                pos.setSpeed(currentSpeed * 0.539957); // knots
                pos.setCourse(random.nextDouble() * 360);
                pos.set(Position.KEY_IGNITION, true);

                // Move position
                lat += (random.nextDouble() - 0.5) * 0.01;
                lon += (random.nextDouble() - 0.5) * 0.01;

                // Alarms
                if ("alarm_sos".equals(sim.profile) && random.nextInt(100) < 1) {
                    pos.set(Position.KEY_ALARM, Position.ALARM_SOS);
                } else if ("alarm_battery".equals(sim.profile) && random.nextInt(100) < 1) {
                    pos.set(Position.KEY_ALARM, Position.ALARM_LOW_BATTERY);
                } else if ("speeding".equals(sim.profile) && currentSpeed > 100) {
                    pos.set(Position.KEY_ALARM, Position.ALARM_OVERSPEED);
                }

            } else {
                // Stopped
                pos.setSpeed(0);
                pos.setCourse(0);
                pos.set(Position.KEY_IGNITION, false);
            }
            pos.setLatitude(lat);
            pos.setLongitude(lon);
            pos.setAltitude(0);

            storage.addObject(pos, new Request(new Columns.Exclude("id")));
        }
    }

    @DELETE
    public Response clear() throws StorageException {
        permissionsService.checkAdmin(getUserId());

        if (task != null) {
            task.cancel(true);
            task = null;
        }

        try {
            List<Device> allDevices = storage.getObjects(Device.class, new Request(new Columns.All()));
            for (Device device : allDevices) {
                boolean isSim = false;
                for (SimDevice sim : simulationDevices) {
                    if (sim.uniqueId.equals(device.getUniqueId())) {
                        isSim = true;
                        break;
                    }
                }

                if (isSim || device.getName().startsWith("Test Device") || device.getUniqueId().startsWith("test")) {
                    try {
                        storage.removePermission(new org.traccar.model.Permission(User.class, getUserId(), Device.class,
                                device.getId()));
                    } catch (Exception e) {
                    }
                    storage.removeObject(Device.class, new Request(new Condition.Equals("id", device.getId())));
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        return Response.noContent().build();
    }
}
