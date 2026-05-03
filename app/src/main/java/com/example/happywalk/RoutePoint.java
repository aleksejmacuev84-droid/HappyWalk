package com.example.happywalk;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Marker;

public class RoutePoint {
    private int id;
    private GeoPoint position;
    private boolean isVisited;
    private Marker marker;

    public RoutePoint(int id, GeoPoint position) {
        this.id = id;
        this.position = position;
        this.isVisited = false;
        this.marker = null;
    }

    public int getId() {
        return id;
    }

    public GeoPoint getPosition() {
        return position;
    }

    public boolean isVisited() {
        return isVisited;
    }

    public void setVisited(boolean visited) {
        isVisited = visited;
    }

    public Marker getMarker() {
        return marker;
    }

    public void setMarker(Marker marker) {
        this.marker = marker;
    }
}
