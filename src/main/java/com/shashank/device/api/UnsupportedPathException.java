package com.shashank.device.api;

public class UnsupportedPathException extends RuntimeException {

    public UnsupportedPathException(String path) {
        super("Unsupported path: " + path);
    }
}
